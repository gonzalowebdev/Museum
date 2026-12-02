package com.gonzalowebdev.museum

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import coil.Coil
import coil.request.ImageRequest
import coil.size.Scale
import coil.size.Size
import org.jbox2d.collision.shapes.PolygonShape
import org.jbox2d.common.Vec2
import org.jbox2d.dynamics.Body
import org.jbox2d.dynamics.BodyDef
import org.jbox2d.dynamics.BodyType
import org.jbox2d.dynamics.FixtureDef
import org.jbox2d.dynamics.World
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * El interior del baúl: los recuerdos caen y se amontonan con física real.
 * Tres capas (fondo, medio, frente) que no chocan entre sí, para que se superpongan como una pila.
 */
class PileView(ctx: Context) : View(ctx), SensorEventListener {
    var onOpen: ((Long) -> Unit)? = null

    private class Piece(val item: Item, val bmp: Bitmap, val body: Body, val w: Float, val h: Float, val layer: Int, val sig: String) {
        var px = 0f
        var py = 0f
        var deg = 0f
    }

    private companion object {
        const val WORLD_W = 8f           // metros que ocupa el ancho de la pantalla
        const val GRAV = 18f
        const val STEP = 1f / 60f
        const val MAX_ACTIVE = 110
        const val NEWEST = 30
        const val FRONT = 12
        const val THUMB = 256
        const val WALL = 0x8000
        const val MAX_ZOOM = 3.5f
        const val LEVELS = 24
        val LAYER_BASE = floatArrayOf(0.45f, 0.72f, 1f)
    }

    private val dens = resources.displayMetrics.density
    private val rnd = Random(7)

    // ---- mundo ----
    private var world: World? = null
    private var ppm = 1f
    private var worldH = 10f
    private var viewH = 0f
    private val pieces = ArrayList<Piece>()
    private val pieceMap = HashMap<Long, Piece>()
    private var order: List<Piece> = emptyList()
    private var orderDirty = true

    // ---- datos ----
    private val bitmaps = HashMap<Long, Bitmap>()
    private val loading = HashSet<Long>()
    private val spawnQ = ArrayDeque<Item>()
    private var allItems: List<Item> = emptyList()
    private var activeIds: Set<Long> = emptySet()
    private var frontIds: Set<Long> = emptySet()
    private var filter: Set<Long>? = null

    // ---- cámara ----
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var anchorX = 0f
    private var anchorY = 0f

    // ---- sensores ----
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var sgx = 0f
    private var sgy = 9.8f
    private var sgz = 0f
    private var lastShake = 0L
    private var lastWakeGx = 0f
    private var lastWakeGy = -GRAV

    // ---- bucle ----
    private var running = false
    private var idle = true
    private var lastNs = 0L
    private var acc = 0f
    private var lastActive = 0L
    private var touching = false
    private val frame = Runnable { tick() }

    // ---- dibujo ----
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint().apply { color = Color.argb(110, 0, 0, 0) }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(60, 255, 255, 255) }
    private val ambient = Paint()
    private val glow = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val vignette = Paint()
    private val dst = RectF()
    private val filters = Array(LEVELS) { i ->
        val g = (255f * (0.08f + 0.92f * i / (LEVELS - 1))).roundToInt()
        LightingColorFilter(Color.rgb(g, g, g), 0)
    }

    // ---- gestos ----
    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var lastT = 0L
    private var moved = false
    private var multi = false
    private val slop = 10f * dens
    private val scaleDet = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
            anchorX = (d.focusX - panX) / zoom
            anchorY = (d.focusY - panY) / zoom
            return true
        }

        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoom = (zoom * d.scaleFactor).coerceIn(1f, MAX_ZOOM)
            panX = d.focusX - anchorX * zoom
            panY = d.focusY - anchorY * zoom
            clampPan()
            invalidate()
            return true
        }
    })

    // ======================= API pública =======================
    fun setItems(list: List<Item>) {
        if (list === allItems) return
        allItems = list
        reconcile()
    }

    fun setFilter(ids: Set<Long>?) {
        if (ids == filter) return
        filter = ids
        orderDirty = true
        reconcile()
        invalidate()
        kick()
    }

    fun shuffle() = shake(26f)

    // ======================= ciclo de vida =======================
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) start() else stop()
    }

    private fun start() {
        if (running) return
        running = true
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        idle = true
        kick()
    }

    private fun stop() {
        running = false
        removeCallbacks(frame)
        sm.unregisterListener(this)
        idle = true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w == 0 || h == 0) return
        viewH = h.toFloat()
        ppm = w / WORLD_W
        worldH = h / ppm
        buildWorld()
        val wf = w.toFloat()
        val hf = h.toFloat()
        ambient.shader = RadialGradient(
            wf * 0.5f, -hf * 0.08f, hf * 1.05f,
            intArrayOf(Color.argb(105, 255, 217, 160), Color.argb(36, 255, 192, 112), Color.argb(0, 0, 0, 0)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        glow.shader = RadialGradient(
            wf * 0.5f, -hf * 0.05f, hf * 0.7f,
            intArrayOf(Color.argb(70, 255, 226, 170), Color.argb(0, 255, 226, 170)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        vignette.shader = RadialGradient(
            wf * 0.5f, hf * 0.4f, max(wf, hf) * 0.8f,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(205, 0, 0, 0)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        reconcile()
        kick()
    }

    private fun buildWorld() {
        pieces.clear(); pieceMap.clear(); spawnQ.clear(); activeIds = emptySet(); orderDirty = true
        val w = World(Vec2(0f, -GRAV))
        w.setSleepingAllowed(true)
        world = w
        fun wall(cx: Float, cy: Float, hx: Float, hy: Float) {
            val bd = BodyDef()
            bd.position.set(cx, cy)
            val b = w.createBody(bd)
            val s = PolygonShape()
            s.setAsBox(hx, hy)
            val fd = FixtureDef()
            fd.shape = s
            fd.friction = 0.6f
            fd.filter.categoryBits = WALL
            fd.filter.maskBits = 0xFFFF
            b.createFixture(fd)
        }
        wall(WORLD_W / 2f, -0.5f, WORLD_W, 0.5f)
        wall(WORLD_W / 2f, worldH + 0.5f, WORLD_W, 0.5f)
        wall(-0.5f, worldH / 2f, 0.5f, worldH)
        wall(WORLD_W + 0.5f, worldH / 2f, 0.5f, worldH)
    }

    // ======================= selección de lo que se ve =======================
    private fun sig(i: Item): String =
        "${i.image}|${i.video}|" + (if (i.isNote) i.title + i.description else if (i.isAudio) i.title else "")

    private fun reconcile() {
        val w = world ?: return
        if (width == 0) return
        val byId = allItems.associateBy { it.id }
        val prio = LinkedHashSet<Long>()
        filter?.let { f -> allItems.filter { it.id in f }.forEach { prio.add(it.id) } }
        val newest = allItems.sortedByDescending { it.createdAt }
        newest.take(NEWEST).forEach { prio.add(it.id) }
        activeIds.forEach { if (byId.containsKey(it)) prio.add(it) }
        allItems.shuffled(rnd).forEach { prio.add(it.id) }
        val desired = prio.take(MAX_ACTIVE).toSet()
        frontIds = newest.take(FRONT).map { it.id }.toSet()
        activeIds = desired

        // sacar lo que ya no corresponde o cambió
        val iter = pieces.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val cur = byId[p.item.id]
            if (cur == null || p.item.id !in desired || sig(cur) != p.sig) {
                w.destroyBody(p.body)
                pieceMap.remove(p.item.id)
                iter.remove()
                bitmaps.remove(p.item.id)
                orderDirty = true
            }
        }
        bitmaps.keys.retainAll(desired)

        // sumar lo que falta
        for (id in desired) {
            if (pieceMap.containsKey(id) || spawnQ.any { q -> q.id == id }) continue
            val item = byId[id] ?: continue
            val b = bitmaps[id]
            if (b != null) spawnQ.add(item) else requestBitmap(item)
        }
        kick()
    }

    private fun requestBitmap(item: Item) {
        if (bitmaps.containsKey(item.id) || !loading.add(item.id)) return
        when {
            item.isNote -> finishBitmap(item, PileBitmaps.note(item))
            item.isAudio -> finishBitmap(item, PileBitmaps.cassette(item))
            item.image.isBlank() -> finishBitmap(item, PileBitmaps.placeholder(item))
            else -> {
                val c = context
                Coil.imageLoader(c).enqueue(
                    ImageRequest.Builder(c).data(imageModel(item)).size(Size(THUMB, THUMB)).scale(Scale.FIT).allowHardware(false)
                        .target(
                            onSuccess = { d ->
                                var b = drawableToBitmap(d)
                                if (item.video) b = PileBitmaps.withPlay(b)
                                finishBitmap(item, b)
                            },
                            onError = { finishBitmap(item, PileBitmaps.placeholder(item)) }
                        ).build()
                )
            }
        }
    }

    private fun drawableToBitmap(d: Drawable): Bitmap {
        if (d is BitmapDrawable && d.bitmap != null) return d.bitmap
        val w = d.intrinsicWidth.coerceAtLeast(1)
        val h = d.intrinsicHeight.coerceAtLeast(1)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        d.setBounds(0, 0, w, h)
        d.draw(c)
        return b
    }

    private fun finishBitmap(item: Item, bmp: Bitmap) {
        loading.remove(item.id)
        if (item.id !in activeIds) return
        bitmaps[item.id] = bmp
        val cur = allItems.firstOrNull { it.id == item.id } ?: return
        if (!pieceMap.containsKey(cur.id) && spawnQ.none { it.id == cur.id }) spawnQ.add(cur)
        kick()
    }

    // ======================= física =======================
    private fun hash01(id: Long): Float = (((id * 2654435761L) ushr 7) and 0xFFFFL).toFloat() / 65535f

    private fun spawnSome() {
        var n = 0
        while (n < 3 && spawnQ.isNotEmpty()) {
            val item = spawnQ.removeFirst()
            if (item.id !in activeIds || pieceMap.containsKey(item.id)) continue
            val bmp = bitmaps[item.id] ?: continue
            createPiece(item, bmp)
            n++
        }
    }

    private fun createPiece(item: Item, bmp: Bitmap) {
        val w = world ?: return
        val aspect = (bmp.width.toFloat() / bmp.height).coerceIn(0.2f, 5f)
        val base = 1.15f + 0.45f * hash01(item.id)
        val pw = if (aspect >= 1f) base else base * aspect
        val ph = if (aspect >= 1f) base / aspect else base
        val layer = if (item.id in frontIds) 2 else ((item.id * 7 + 3) % 3).toInt()
        val bd = BodyDef()
        bd.type = BodyType.DYNAMIC
        val minX = pw / 2f + 0.25f
        val maxX = max(minX, WORLD_W - pw / 2f - 0.25f)
        bd.position.set(minX + rnd.nextFloat() * (maxX - minX), worldH - ph / 2f - 0.3f - rnd.nextFloat() * 1.2f)
        bd.angle = (rnd.nextFloat() - 0.5f) * 1.2f
        bd.linearDamping = 0.25f
        bd.angularDamping = 0.9f
        bd.allowSleep = true
        val body = w.createBody(bd)
        val s = PolygonShape()
        s.setAsBox(pw / 2f, ph / 2f)
        val fd = FixtureDef()
        fd.shape = s
        fd.density = 1f
        fd.friction = 0.55f
        fd.restitution = 0.12f
        fd.filter.categoryBits = 1 shl layer
        fd.filter.maskBits = (1 shl layer) or WALL
        body.createFixture(fd)
        val p = Piece(item, bmp, body, pw, ph, layer, sig(item))
        pieces.add(p)
        pieceMap[item.id] = p
        orderDirty = true
    }

    private fun wakeAll() { for (p in pieces) p.body.setAwake(true) }

    private fun applyGravity(w: World) {
        val gm = hypot(sgx, sgy)
        val tx: Float
        val ty: Float
        if (gm < 1.2f) {
            tx = 0f; ty = -GRAV * 0.5f
        } else {
            val k = (gm / 9.81f).coerceIn(0.4f, 1f) * GRAV / gm
            tx = -sgx * k; ty = -sgy * k
        }
        w.setGravity(Vec2(tx, ty))
        if (hypot(tx - lastWakeGx, ty - lastWakeGy) > 2f) {
            lastWakeGx = tx; lastWakeGy = ty
            wakeAll()
            lastActive = SystemClock.uptimeMillis()
        }
    }

    private fun shake(mag: Float) {
        val s = min(mag, 35f) * 0.25f
        for (p in pieces) {
            val m = p.body.mass
            p.body.applyLinearImpulse(
                Vec2((rnd.nextFloat() - 0.5f) * 2f * s * m, (rnd.nextFloat() * 1.3f - 0.3f) * s * m * 1.2f),
                p.body.worldCenter, true
            )
            p.body.applyAngularImpulse((rnd.nextFloat() - 0.5f) * s * m * 0.8f)
        }
        kick()
    }

    // ======================= bucle =======================
    private fun kick() {
        lastActive = SystemClock.uptimeMillis()
        if (running && idle) {
            idle = false
            lastNs = System.nanoTime()
            postOnAnimation(frame)
        }
    }

    private fun tick() {
        if (!running) return
        val w = world
        val now = System.nanoTime()
        val dt = min((now - lastNs) / 1e9f, 1f / 20f)
        lastNs = now
        if (w != null) {
            spawnSome()
            applyGravity(w)
            acc += dt
            var n = 0
            while (acc >= STEP && n < 3) { w.step(STEP, 6, 3); acc -= STEP; n++ }
            if (n == 3) acc = 0f
        }
        invalidate()
        val busy = spawnQ.isNotEmpty() || touching || SystemClock.uptimeMillis() - lastActive < 700 || pieces.any { it.body.isAwake }
        if (busy) postOnAnimation(frame) else idle = true
    }

    // ======================= sensores =======================
    override fun onSensorChanged(e: SensorEvent) {
        val ax = e.values[0]
        val ay = e.values[1]
        val az = e.values[2]
        sgx += (ax - sgx) * 0.12f
        sgy += (ay - sgy) * 0.12f
        sgz += (az - sgz) * 0.12f
        val lx = ax - sgx
        val ly = ay - sgy
        val lz = az - sgz
        val mag = sqrt(lx * lx + ly * ly + lz * lz)
        val now = SystemClock.uptimeMillis()
        if (mag > 12f && now - lastShake > 300) {
            lastShake = now
            shake(mag)
        } else if (idle) {
            val gm = hypot(sgx, sgy)
            val tx = if (gm < 1.2f) 0f else -sgx / gm * GRAV
            val ty = if (gm < 1.2f) -GRAV * 0.5f else -sgy / gm * GRAV
            if (hypot(tx - lastWakeGx, ty - lastWakeGy) > 2f) kick()
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    // ======================= dibujo =======================
    private fun rebuildOrder() {
        val f = filter
        val un = ArrayList<Piece>()
        val ma = ArrayList<Piece>()
        for (layer in 0..2) for (p in pieces) if (p.layer == layer) {
            if (f == null || f.contains(p.item.id)) ma.add(p) else un.add(p)
        }
        order = un + ma
        orderDirty = false
    }

    private fun light(px: Float, py: Float): Float {
        val w = width.toFloat()
        val h = max(1f, viewH)
        val dx = abs(px - w / 2f) / w
        return (1f - 0.55f * dx - 0.3f * (py / h)).coerceIn(0.3f, 1f)
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.rgb(8, 7, 6))
        c.drawPaint(ambient)
        c.save()
        c.translate(panX, panY)
        c.scale(zoom, zoom)
        if (orderDirty) rebuildOrder()
        val f = filter
        for (p in order) {
            val pos = p.body.position
            val px = pos.x * ppm
            val py = viewH - pos.y * ppm
            val deg = -p.body.angle * 57.29578f
            p.px = px; p.py = py; p.deg = deg
            val hw = p.w * ppm / 2f
            val hh = p.h * ppm / 2f
            var lvl = LAYER_BASE[p.layer] * light(px, py)
            if (f != null) lvl = if (f.contains(p.item.id)) min(1f, lvl * 1.25f + 0.12f) else lvl * 0.2f
            paint.colorFilter = filters[(lvl.coerceIn(0f, 1f) * (LEVELS - 1)).roundToInt()]
            c.save()
            c.translate(px, py)
            c.rotate(deg)
            val sh = 3f * dens
            c.drawRect(-hw + sh, -hh + sh * 1.3f, hw + sh, hh + sh * 1.3f, shadowPaint)
            dst.set(-hw, -hh, hw, hh)
            c.drawBitmap(p.bmp, null, dst, paint)
            c.drawRect(dst, edgePaint)
            c.restore()
        }
        c.restore()
        c.drawPaint(glow)
        c.drawPaint(vignette)
    }

    // ======================= toques =======================
    private fun clampPan() {
        val w = width.toFloat()
        val h = viewH
        panX = panX.coerceIn(w - w * zoom, 0f)
        panY = panY.coerceIn(h - h * zoom, 0f)
    }

    private fun pieceAt(sx: Float, sy: Float): Piece? {
        val x = (sx - panX) / zoom
        val y = (sy - panY) / zoom
        val f = filter
        for (i in order.indices.reversed()) {
            val p = order[i]
            if (f != null && !f.contains(p.item.id)) continue
            val th = Math.toRadians(p.deg.toDouble())
            val cs = cos(th).toFloat()
            val sn = sin(th).toFloat()
            val dx = x - p.px
            val dy = y - p.py
            val lx = dx * cs + dy * sn
            val ly = -dx * sn + dy * cs
            if (abs(lx) <= p.w * ppm / 2f && abs(ly) <= p.h * ppm / 2f) return p
        }
        return null
    }

    private fun stir(x: Float, y: Float, vx: Float, vy: Float) {
        val wx = (x - panX) / zoom
        val wy = (y - panY) / zoom
        val r = 85f * dens / zoom
        var mx = vx / zoom / ppm
        var my = -vy / zoom / ppm
        val len = hypot(mx, my)
        if (len > 22f) { mx *= 22f / len; my *= 22f / len }
        val point = Vec2(wx / ppm, (viewH - wy) / ppm)
        for (p in pieces) {
            val d = hypot(p.px - wx, p.py - wy)
            if (d > r) continue
            val k = (1f - d / r) * p.body.mass * 0.55f
            p.body.applyLinearImpulse(Vec2(mx * k, my * k), point, true)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaleDet.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; downT = e.eventTime
                lastX = e.x; lastY = e.y; lastT = e.eventTime
                moved = false; multi = false; touching = true
                parent?.requestDisallowInterceptTouchEvent(true)
                kick()
            }
            MotionEvent.ACTION_POINTER_DOWN -> multi = true
            MotionEvent.ACTION_MOVE -> {
                if (!multi && !scaleDet.isInProgress && e.pointerCount == 1) {
                    if (!moved && hypot(e.x - downX, e.y - downY) > slop) moved = true
                    if (moved) {
                        val dt = max(1L, e.eventTime - lastT) / 1000f
                        stir(e.x, e.y, (e.x - lastX) / dt, (e.y - lastY) / dt)
                        kick()
                    }
                    lastX = e.x; lastY = e.y; lastT = e.eventTime
                }
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                if (!moved && !multi && e.eventTime - downT < 350) pieceAt(e.x, e.y)?.let { onOpen?.invoke(it.item.id) }
                if (zoom < 1.03f) { zoom = 1f; panX = 0f; panY = 0f; invalidate() }
            }
            MotionEvent.ACTION_CANCEL -> touching = false
        }
        return true
    }
}
