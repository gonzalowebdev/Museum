package com.gonzalowebdev.museum

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import coil.Coil
import coil.request.ImageRequest
import coil.size.Scale
import coil.size.Size
import org.jbox2d.callbacks.ContactImpulse
import org.jbox2d.callbacks.ContactListener
import org.jbox2d.collision.Manifold
import org.jbox2d.collision.shapes.PolygonShape
import org.jbox2d.common.Vec2
import org.jbox2d.dynamics.Body
import org.jbox2d.dynamics.BodyDef
import org.jbox2d.dynamics.BodyType
import org.jbox2d.dynamics.Filter
import org.jbox2d.dynamics.FixtureDef
import org.jbox2d.dynamics.joints.MouseJoint
import org.jbox2d.dynamics.joints.MouseJointDef
import org.jbox2d.dynamics.World
import org.jbox2d.dynamics.contacts.Contact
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
 * El espacio donde viven los recuerdos: caen y se amontonan con física real, bajo un rayo de luz
 * que entra desde arriba a la derecha. Tres capas (fondo, medio, frente) que no chocan entre sí.
 */
class PileView(ctx: Context) : View(ctx), SensorEventListener {
    var onOpen: ((Long) -> Unit)? = null
    var hapticsOn: Boolean
        get() = fx.hapticsOn
        set(v) { fx.hapticsOn = v }
    var soundsOn: Boolean
        get() = fx.soundsOn
        set(v) { fx.soundsOn = v }

    private class Piece(val item: Item, val bmp: Bitmap, val body: Body, val w: Float, val h: Float, val layer: Int, val sig: String) {
        var px = 0f
        var py = 0f
        var deg = 0f
    }

    private class Impact(val x: Float, val y: Float, val v: Float, val size: Float)

    private companion object {
        const val WORLD_W = 8f           // metros que ocupa el ancho de la pantalla
        const val GRAV = 30f             // más pesado: caen rápido y se asientan con peso
        const val STEP = 1f / 60f
        const val MAX_ACTIVE = 110
        const val NEWEST = 30
        const val FRONT = 12
        const val THUMB = 256
        const val WALL = 0x8000
        const val MAX_ZOOM = 3.5f
        const val LEVELS = 24
        const val MAXD = 420             // partículas de polvo
        const val FLOOR_FRAC = 0.085f    // alto de la base de madera
        const val SIDE_FRAC = 0.03f      // ancho de las paredes laterales
        const val BEAM_TAN = 0.15f       // apertura del rayo
        val LAYER_BASE = floatArrayOf(0.5f, 0.75f, 1f)
    }

    private val dens = resources.displayMetrics.density
    private val rnd = Random(7)
    private val fx = PileFeedback(ctx)

    // ---- mundo ----
    private var world: World? = null
    private var ppm = 1f
    private var worldH = 10f
    private var viewH = 0f
    private val pieces = ArrayList<Piece>()
    private val pieceMap = HashMap<Long, Piece>()
    private var order: List<Piece> = emptyList()
    private var orderDirty = true
    private val impacts = ArrayList<Impact>()
    private var groundBody: Body? = null
    private var floorM = 0f
    private var sideM = 0f
    private var heldPiece: Piece? = null
    private var heldJoint: MouseJoint? = null
    private var lastDrag = 0L
    private var lastSpawn = 0L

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

    // ---- luz (rayo que entra desde arriba a la derecha) ----
    private var bsx = 0f
    private var bsy = 0f
    private var bdx = 0f
    private var bdy = 1f
    private var bnx = 1f
    private var bny = 0f
    private var bhw0 = 0f
    private var blen = 1f
    private var bgBmp: Bitmap? = null
    private var hazeBmp: Bitmap? = null
    private val hazePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val hazeDst = RectF()
    private val dustSprite: Bitmap by lazy {
        val d = 48
        val b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            d / 2f, d / 2f, d / 2f,
            intArrayOf(Color.argb(255, 255, 244, 220), Color.argb(190, 255, 238, 205), Color.argb(0, 255, 230, 190)),
            floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP
        )
        Canvas(b).drawCircle(d / 2f, d / 2f, d / 2f, p)
        b
    }

    // ---- polvo ----
    private val dX = FloatArray(MAXD)
    private val dY = FloatArray(MAXD)
    private val dVX = FloatArray(MAXD)
    private val dVY = FloatArray(MAXD)
    private val dLife = FloatArray(MAXD)
    private val dMax = FloatArray(MAXD)
    private val dSz = FloatArray(MAXD)
    private val dSeed = FloatArray(MAXD)
    private var dNext = 0
    private var dAlive = 0
    private var dustT = 0f
    private val dustPaint = Paint(Paint.ANTI_ALIAS_FLAG)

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
    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint().apply { color = Color.argb(120, 0, 0, 0) }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.argb(60, 255, 255, 255) }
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
    private var lastRustle = 0L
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
        fx.start()
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        idle = true
        kick()
    }

    private fun stop() {
        running = false
        removeCallbacks(frame)
        sm.unregisterListener(this)
        fx.stop()
        idle = true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w == 0 || h == 0) return
        viewH = h.toFloat()
        ppm = w / WORLD_W
        worldH = h / ppm
        buildWorld()
        buildBackground(w, h)
        val wf = w.toFloat()
        val hf = h.toFloat()
        vignette.shader = RadialGradient(
            wf * 0.55f, hf * 0.45f, max(wf, hf) * 0.85f,
            intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(190, 0, 0, 0)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        reconcile()
        kick()
    }

    private fun buildWorld() {
        pieces.clear(); pieceMap.clear(); spawnQ.clear(); impacts.clear(); activeIds = emptySet(); orderDirty = true
        heldPiece = null; heldJoint = null
        floorM = worldH * FLOOR_FRAC
        sideM = WORLD_W * SIDE_FRAC
        val w = World(Vec2(0f, -GRAV))
        w.setSleepingAllowed(true)
        w.setContactListener(object : ContactListener {
            override fun beginContact(c: Contact) {}
            override fun endContact(c: Contact) {}
            override fun preSolve(c: Contact, old: Manifold) {}
            override fun postSolve(c: Contact, imp: ContactImpulse) { onImpact(c, imp) }
        })
        world = w
        fun wall(cx: Float, cy: Float, hx: Float, hy: Float): Body {
            val bd = BodyDef()
            bd.position.set(cx, cy)
            val b = w.createBody(bd)
            val s = PolygonShape()
            s.setAsBox(hx, hy)
            val fd = FixtureDef()
            fd.shape = s
            fd.friction = 0.7f
            fd.filter.categoryBits = WALL
            fd.filter.maskBits = 0xFFFF
            b.createFixture(fd)
            return b
        }
        groundBody = wall(WORLD_W / 2f, floorM - 0.5f, WORLD_W, 0.5f)
        wall(WORLD_W / 2f, worldH + 0.5f, WORLD_W, 0.5f)
        wall(sideM - 0.5f, worldH / 2f, 0.5f, worldH)
        wall(WORLD_W - sideM + 0.5f, worldH / 2f, 0.5f, worldH)
    }

    // ======================= fondo, textura y rayo de luz =======================
    private fun beamPath(k: Float): Path {
        val hwEnd = (bhw0 + blen * BEAM_TAN) * k
        val hwStart = bhw0 * k
        return Path().apply {
            moveTo(bsx + bnx * hwStart, bsy + bny * hwStart)
            lineTo(bsx + bdx * blen + bnx * hwEnd, bsy + bdy * blen + bny * hwEnd)
            lineTo(bsx + bdx * blen - bnx * hwEnd, bsy + bdy * blen - bny * hwEnd)
            lineTo(bsx - bnx * hwStart, bsy - bny * hwStart)
            close()
        }
    }

    private fun makeGrain(): Bitmap {
        val s = 256
        val px = IntArray(s * s)
        val r = Random(11)
        val col = FloatArray(s) { (r.nextFloat() - 0.5f) * 0.5f }
        for (y in 0 until s) for (x in 0 until s) {
            var v = 0.5f + col[x] * 0.4f + (r.nextFloat() - 0.5f) * 0.32f
            v += sin(y * 0.045f + col[x] * 9f) * 0.06f
            val g = (v.coerceIn(0f, 1f) * 255f).toInt()
            px[y * s + x] = Color.argb(255, g, (g * 0.9f).toInt(), (g * 0.76f).toInt())
        }
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        b.setPixels(px, 0, s, 0, 0, s, s)
        return b
    }

    private fun buildBackground(w: Int, h: Int) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        // el rayo nace arriba a la derecha (fuera de pantalla) y cae en diagonal hacia abajo a la izquierda
        bsx = wf * 1.05f
        bsy = -hf * 0.07f
        val tx = wf * 0.30f
        val ty = hf * 0.97f
        val len = hypot(tx - bsx, ty - bsy)
        bdx = (tx - bsx) / len
        bdy = (ty - bsy) / len
        bnx = -bdy
        bny = bdx
        bhw0 = wf * 0.085f
        blen = len * 1.2f

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(9, 8, 7))
        val grainBmp = makeGrain()
        val gp = Paint().apply { shader = BitmapShader(grainBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
        gp.alpha = 42
        c.drawPaint(gp)
        // tablones: costuras verticales apenas marcadas
        val seam = Paint().apply { color = Color.argb(80, 0, 0, 0); strokeWidth = 3f * dens }
        val seamHi = Paint().apply { color = Color.argb(16, 255, 235, 200); strokeWidth = 1.5f * dens }
        val plank = wf / 3.3f
        var x = plank * 0.6f
        while (x < wf) {
            c.drawLine(x, 0f, x, hf, seam)
            c.drawLine(x + 2.5f * dens, 0f, x + 2.5f * dens, hf, seamHi)
            x += plank
        }
        // la base: suelo de tablones y paredes laterales, para que las piezas se apoyen en algo
        val floorH = hf * FLOOR_FRAC
        val sideW = wf * SIDE_FRAC
        val fy = hf - floorH
        c.drawRect(0f, fy, wf, hf, Paint().apply { color = Color.rgb(31, 23, 17) })
        val floorGrain = Paint().apply {
            shader = BitmapShader(grainBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                .also { sh -> sh.setLocalMatrix(Matrix().apply { setRotate(90f) }) }
            alpha = 95
        }
        c.save(); c.clipRect(0f, fy, wf, hf); c.drawPaint(floorGrain); c.restore()
        val fseam = Paint().apply { color = Color.argb(110, 0, 0, 0); strokeWidth = 2.5f * dens }
        val fseamHi = Paint().apply { color = Color.argb(14, 255, 235, 200); strokeWidth = 1.2f * dens }
        for (k in floatArrayOf(0.36f, 0.70f)) {
            val yy = fy + floorH * k
            c.drawLine(0f, yy, wf, yy, fseam)
            c.drawLine(0f, yy + 2f * dens, wf, yy + 2f * dens, fseamHi)
        }
        c.drawLine(0f, fy, wf, fy, Paint().apply { color = Color.argb(70, 255, 235, 200); strokeWidth = 2f * dens })
        c.drawRect(0f, hf - 5f * dens, wf, hf, Paint().apply { color = Color.argb(170, 0, 0, 0) })
        // sombra de contacto donde la pared se une con el suelo y con los costados
        c.drawRect(0f, fy - 34f * dens, wf, fy, Paint().apply {
            shader = LinearGradient(0f, fy - 34f * dens, 0f, fy, Color.argb(0, 0, 0, 0), Color.argb(170, 0, 0, 0), Shader.TileMode.CLAMP)
        })
        c.drawRect(0f, 0f, sideW * 2.6f, fy, Paint().apply {
            shader = LinearGradient(0f, 0f, sideW * 2.6f, 0f, Color.argb(230, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP)
        })
        c.drawRect(wf - sideW * 2.6f, 0f, wf, fy, Paint().apply {
            shader = LinearGradient(wf, 0f, wf - sideW * 2.6f, 0f, Color.argb(230, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP)
        })
        val edgeHi = Paint().apply { color = Color.argb(26, 255, 235, 200); strokeWidth = 1.5f * dens }
        c.drawLine(sideW, 0f, sideW, fy, edgeHi)
        c.drawLine(wf - sideW, 0f, wf - sideW, fy, edgeHi)

        // la veta se nota más donde pega la luz, con borde suave
        val lit = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val lc = Canvas(lit)
        gp.alpha = 135
        lc.drawPaint(gp)
        val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            maskFilter = BlurMaskFilter(8f * dens, BlurMaskFilter.Blur.NORMAL)
        }
        Canvas(mask).drawPath(beamPath(1f), mp)
        lc.drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        c.drawBitmap(lit, 0f, 0f, null)
        lit.recycle()
        mask.recycle()
        // el rayo: tres capas con el borde apenas difuminado
        val ks = floatArrayOf(1f, 0.8f, 0.55f)
        val al = intArrayOf(56, 48, 42)
        val blur = floatArrayOf(10f, 7f, 4f)
        val stops = floatArrayOf(0f, 0.55f, 1f)
        for (i in 0..2) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.maskFilter = BlurMaskFilter(blur[i] * dens, BlurMaskFilter.Blur.NORMAL)
            p.shader = LinearGradient(
                bsx, bsy, bsx + bdx * blen, bsy + bdy * blen,
                intArrayOf(Color.argb(al[i], 255, 229, 178), Color.argb(al[i] * 6 / 10, 255, 229, 178), Color.argb(0, 255, 229, 178)),
                stops, Shader.TileMode.CLAMP
            )
            c.drawPath(beamPath(ks[i]), p)
        }
        // charco de luz sobre el suelo, donde el rayo llega abajo
        if (bdy > 0.05f) {
            val tt = ((hf - floorH * 0.5f) - bsy) / bdy
            val cx = bsx + bdx * tt
            val hwp = bhw0 + tt * BEAM_TAN
            val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(60, 255, 229, 178)
                maskFilter = BlurMaskFilter(14f * dens, BlurMaskFilter.Blur.NORMAL)
            }
            c.drawOval(RectF(cx - hwp * 1.05f, fy + floorH * 0.12f, cx + hwp * 1.05f, hf - floorH * 0.16f), pp)
        }
        bgBmp = bmp

        // neblina de luz sobre las piezas: baja resolución y borde suave, se dibuja con SCREEN
        val hb = Bitmap.createBitmap(max(1, w / 3), max(1, h / 3), Bitmap.Config.ARGB_8888)
        val hc = Canvas(hb)
        hc.scale(1f / 3f, 1f / 3f)
        val hks = floatArrayOf(1f, 0.9f, 0.8f, 0.7f)
        for (k in hks) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.maskFilter = BlurMaskFilter(10f * dens, BlurMaskFilter.Blur.NORMAL)
            p.shader = LinearGradient(
                bsx, bsy, bsx + bdx * blen, bsy + bdy * blen,
                intArrayOf(Color.argb(9, 255, 229, 178), Color.argb(6, 255, 229, 178), Color.argb(0, 255, 229, 178)),
                stops, Shader.TileMode.CLAMP
            )
            hc.drawPath(beamPath(k), p)
        }
        hazeBmp = hb
        hazeDst.set(0f, 0f, wf, hf)
    }

    /** 0 = fuera del rayo, 1 = en pleno rayo. Se calcula en coordenadas de pantalla. */
    private fun beamIn(sx: Float, sy: Float): Float {
        val vx = sx - bsx
        val vy = sy - bsy
        val t = vx * bdx + vy * bdy
        if (t < 0f) return 0f
        val perp = abs(vx * bnx + vy * bny)
        val hw = bhw0 + t * BEAM_TAN
        val edge = ((hw - perp) / (hw * 0.30f)).coerceIn(0f, 1f)
        val fall = (1f - 0.5f * (t / blen)).coerceIn(0.45f, 1f)
        return edge * fall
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

        val iter = pieces.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            val cur = byId[p.item.id]
            if (cur == null || p.item.id !in desired || sig(cur) != p.sig) {
                if (p === heldPiece) { heldJoint = null; heldPiece = null }
                w.destroyBody(p.body)
                pieceMap.remove(p.item.id)
                iter.remove()
                bitmaps.remove(p.item.id)
                orderDirty = true
            }
        }
        bitmaps.keys.retainAll(desired)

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
            lastSpawn = SystemClock.uptimeMillis()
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
        val minX = pw / 2f + sideM + 0.15f
        val maxX = max(minX, WORLD_W - sideM - pw / 2f - 0.15f)
        bd.position.set(minX + rnd.nextFloat() * (maxX - minX), worldH - ph / 2f - 0.3f - rnd.nextFloat() * 1.2f)
        bd.angle = (rnd.nextFloat() - 0.5f) * 1.2f
        bd.linearDamping = 0.12f
        bd.angularDamping = 1.4f
        bd.allowSleep = true
        bd.userData = max(pw, ph)
        val body = w.createBody(bd)
        val s = PolygonShape()
        s.setAsBox(pw / 2f, ph / 2f)
        val fd = FixtureDef()
        fd.shape = s
        fd.density = 1f
        fd.friction = 0.8f
        fd.restitution = 0.04f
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
        if (hypot(tx - lastWakeGx, ty - lastWakeGy) > 3f) {
            lastWakeGx = tx; lastWakeGy = ty
            wakeAll()
            lastActive = SystemClock.uptimeMillis()
        }
    }

    /** Al mezclar con fuerza, algunos recuerdos salen de la vista y entran otros que estaban ocultos. */
    private fun rotateHidden() {
        val hidden = allItems.filter { it.id !in activeIds }
        if (hidden.isEmpty()) return
        val drop = pieces.filter { it.item.id !in frontIds }.shuffled(rnd).take(min(18, hidden.size)).map { it.item.id }.toSet()
        if (drop.isEmpty()) return
        val pick = hidden.shuffled(rnd).take(drop.size).map { it.id }
        activeIds = (activeIds - drop) + pick
        reconcile()
    }

    private fun shake(mag: Float) {
        if (mag >= 20f) rotateHidden()
        val s = min(mag, 35f) * 0.36f
        for (p in pieces) {
            val m = p.body.mass
            p.body.applyLinearImpulse(
                Vec2((rnd.nextFloat() - 0.5f) * 2f * s * m, (rnd.nextFloat() * 1.3f - 0.3f) * s * m * 1.2f),
                p.body.worldCenter, true
            )
            p.body.applyAngularImpulse((rnd.nextFloat() - 0.5f) * s * m * 0.8f)
        }
        // nube de polvo desde distintos puntos de la pila
        if (pieces.isNotEmpty()) repeat(18) {
            val p = pieces[rnd.nextInt(pieces.size)]
            puff(p.px, p.py, 6, 150f * dens)
        }
        fx.shake(mag)
        kick()
    }

    // ---- golpes: sonido, vibración y polvo ----
    private fun onImpact(c: Contact, imp: ContactImpulse) {
        if (impacts.size >= 12) return
        var n = 0f
        for (i in 0 until imp.count) n = max(n, imp.normalImpulses[i])
        val a = c.fixtureA.body
        val b = c.fixtureB.body
        val dyn = if (a.type == BodyType.DYNAMIC) a else b
        if (dyn.type != BodyType.DYNAMIC) return
        val v = n / max(dyn.mass, 0.1f)
        if (v < 1.6f) return
        val pos = dyn.position
        impacts.add(Impact(pos.x * ppm, viewH - pos.y * ppm, v, (dyn.userData as? Float) ?: 1.2f))
    }

    private fun processImpacts() {
        if (impacts.isEmpty()) return
        impacts.sortByDescending { it.v }
        val quiet = SystemClock.uptimeMillis() - lastSpawn < 1500
        val top = impacts[0]
        for (i in 0 until min(3, impacts.size)) {
            val im = impacts[i]
            fx.impact(im.v, im.size, quiet)
            if (im.v > 2.4f) puff(im.x, im.y, min(12, 4 + (im.v * 0.8f).toInt()), 70f * dens)
        }
        if (!quiet) fx.impactBuzz(top.v)
        impacts.clear()
    }

    // ---- polvo ----
    private fun puff(wx: Float, wy: Float, n: Int, speed: Float) {
        repeat(n) {
            val i = dNext
            dNext = (dNext + 1) % MAXD
            val a = rnd.nextFloat() * 6.2832f
            val sp = speed * (0.25f + rnd.nextFloat() * 0.75f)
            dX[i] = wx + (rnd.nextFloat() - 0.5f) * 26f * dens
            dY[i] = wy + (rnd.nextFloat() - 0.5f) * 26f * dens
            dVX[i] = cos(a) * sp
            dVY[i] = sin(a) * sp - (16f + rnd.nextFloat() * 28f) * dens   // el polvo sube despacio
            dMax[i] = 4f + rnd.nextFloat() * 4.5f
            dLife[i] = dMax[i]
            dSz[i] = (0.5f + rnd.nextFloat() * 1.0f) * dens
            dSeed[i] = rnd.nextFloat() * 6.28f
        }
        dAlive = max(dAlive, 1)
        kick()
    }

    private fun updateDust(dt: Float) {
        if (dAlive == 0) return
        dustT += dt
        var alive = 0
        val drag = 1f - min(1f, 1.1f * dt)
        for (i in 0 until MAXD) {
            if (dLife[i] <= 0f) continue
            dLife[i] -= dt
            if (dLife[i] <= 0f) continue
            alive++
            dX[i] += dVX[i] * dt
            dY[i] += dVY[i] * dt
            dVX[i] = dVX[i] * drag + sin(dustT * 1.3f + dSeed[i]) * 22f * dens * dt
            dVY[i] = dVY[i] * drag + (-5f * dens + cos(dustT * 0.9f + dSeed[i]) * 7f * dens) * dt
        }
        dAlive = alive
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
            processImpacts()
        }
        updateDust(dt)
        invalidate()
        val busy = spawnQ.isNotEmpty() || touching || dAlive > 0 ||
            SystemClock.uptimeMillis() - lastActive < 700 || pieces.any { it.body.isAwake }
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
            if (hypot(tx - lastWakeGx, ty - lastWakeGy) > 3f) kick()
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

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.rgb(9, 8, 7))
        c.save()
        c.translate(panX, panY)
        c.scale(zoom, zoom)
        bgBmp?.let { c.drawBitmap(it, 0f, 0f, bgPaint) }
        if (orderDirty) rebuildOrder()
        val f = filter
        val held = heldPiece
        for (p in order) if (p !== held) drawPiece(c, p, f, 1f)
        if (held != null) drawPiece(c, held, f, 1.07f)
        // polvo en suspensión: casi invisible en la sombra, brilla al cruzar el rayo de luz
        if (dAlive > 0) {
            for (i in 0 until MAXD) {
                val l = dLife[i]
                if (l <= 0f) continue
                val inB = beamIn(dX[i], dY[i])
                val fade = min(1f, (dMax[i] - l) / 0.2f) * min(1f, l / 1.5f)
                val twinkle = 0.8f + 0.2f * sin(dustT * 4f + dSeed[i])
                val a = (fade * (0.10f + 0.90f * inB) * twinkle * 235f).toInt().coerceIn(0, 255)
                if (a < 8) continue
                val r = dSz[i] * (0.9f + 0.5f * inB)
                dustPaint.alpha = a
                dst.set(dX[i] - r, dY[i] - r, dX[i] + r, dY[i] + r)
                c.drawBitmap(dustSprite, null, dst, dustPaint)
            }
        }
        hazeBmp?.let { c.drawBitmap(it, null, hazeDst, hazePaint) }
        c.restore()
        c.drawPaint(vignette)
    }

    private fun drawPiece(c: Canvas, p: Piece, f: Set<Long>?, lift: Float) {
        val pos = p.body.position
        val px = pos.x * ppm
        val py = viewH - pos.y * ppm
        val deg = -p.body.angle * 57.29578f
        p.px = px; p.py = py; p.deg = deg
        val hw = p.w * ppm / 2f
        val hh = p.h * ppm / 2f
        var lvl = LAYER_BASE[p.layer] * (0.3f + 0.7f * beamIn(px, py))
        if (f != null) lvl = if (f.contains(p.item.id)) min(1f, lvl * 1.3f + 0.14f) else lvl * 0.2f
        if (lift > 1f) lvl = min(1f, lvl + 0.2f)
        paint.colorFilter = filters[(lvl.coerceIn(0f, 1f) * (LEVELS - 1)).roundToInt()]
        c.save()
        c.translate(px, py)
        c.rotate(deg)
        c.scale(lift, lift)
        val sh = 3f * dens * lift * lift
        c.drawRect(-hw + sh, -hh + sh * 1.3f, hw + sh, hh + sh * 1.3f, shadowPaint)
        dst.set(-hw, -hh, hw, hh)
        c.drawBitmap(p.bmp, null, dst, paint)
        c.drawRect(dst, edgePaint)
        c.restore()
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

    private fun toMeters(sx: Float, sy: Float): Vec2 {
        val wx = (sx - panX) / zoom
        val wy = (sy - panY) / zoom
        return Vec2(
            (wx / ppm).coerceIn(sideM, WORLD_W - sideM),
            ((viewH - wy) / ppm).coerceIn(floorM, worldH)
        )
    }

    /** Agarra una pieza: la sigue al dedo con un resorte (pesa), y mientras está en la mano no choca con otras piezas. */
    private fun grab(p: Piece, sx: Float, sy: Float) {
        val w = world ?: return
        val gb = groundBody ?: return
        release()
        val fixture = p.body.fixtureList ?: return
        val flt = Filter()
        flt.categoryBits = 1 shl p.layer
        flt.maskBits = WALL
        fixture.setFilterData(flt)
        val t = toMeters(sx, sy)
        val md = MouseJointDef()
        md.bodyA = gb
        md.bodyB = p.body
        md.target.set(t.x, t.y)
        md.maxForce = 140f * p.body.mass
        md.frequencyHz = 6f
        md.dampingRatio = 0.9f
        heldJoint = w.createJoint(md) as? MouseJoint
        heldPiece = p
        p.body.setAwake(true)
        fx.pick()
        kick()
    }

    /** Suelta la pieza: vuelve a chocar con las de su capa y cae sin salir disparada. */
    private fun release() {
        val w = world
        val j = heldJoint
        val p = heldPiece
        if (w != null && j != null) w.destroyJoint(j)
        if (p != null) {
            val fixture = p.body.fixtureList
            if (fixture != null) {
                val flt = Filter()
                flt.categoryBits = 1 shl p.layer
                flt.maskBits = (1 shl p.layer) or WALL
                fixture.setFilterData(flt)
            }
            val v = p.body.linearVelocity
            val sp = v.length()
            if (sp > 5f) p.body.setLinearVelocity(Vec2(v.x * 5f / sp, v.y * 5f / sp))
            p.body.setAwake(true)
        }
        heldJoint = null
        heldPiece = null
        orderDirty = true
        kick()
    }

    /** Arrastrar sobre un espacio vacío solo roza suavemente las piezas cercanas. */
    private fun sweep(x: Float, y: Float, vx: Float, vy: Float): Int {
        val wx = (x - panX) / zoom
        val wy = (y - panY) / zoom
        val r = 55f * dens / zoom
        var mx = vx / zoom / ppm
        var my = -vy / zoom / ppm
        val len = hypot(mx, my)
        if (len > 4f) { mx *= 4f / len; my *= 4f / len }
        val point = Vec2(wx / ppm, (viewH - wy) / ppm)
        var touched = 0
        for (p in pieces) {
            val d = hypot(p.px - wx, p.py - wy)
            if (d > r) continue
            touched++
            val k = (1f - d / r) * p.body.mass * 0.05f
            p.body.applyLinearImpulse(Vec2(mx * k, my * k), point, true)
        }
        return touched
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaleDet.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; downT = e.eventTime
                lastX = e.x; lastY = e.y; lastT = e.eventTime
                moved = false; multi = false; touching = true
                parent?.requestDisallowInterceptTouchEvent(true)
                pieceAt(e.x, e.y)?.let { grab(it, e.x, e.y) }
                kick()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multi = true
                release()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!multi && !scaleDet.isInProgress && e.pointerCount == 1) {
                    if (!moved && hypot(e.x - downX, e.y - downY) > slop) moved = true
                    val dt = max(1L, e.eventTime - lastT) / 1000f
                    val vx = (e.x - lastX) / dt
                    val vy = (e.y - lastY) / dt
                    val speed = hypot(vx, vy)
                    val joint = heldJoint
                    if (joint != null) {
                        joint.setTarget(toMeters(e.x, e.y))
                        heldPiece?.body?.setAwake(true)
                        val now = SystemClock.uptimeMillis()
                        if (moved && speed > 350f && now - lastDrag > 140) {
                            lastDrag = now
                            fx.rustle(speed * 0.6f)
                            heldPiece?.let { puff(it.px, it.py, 1, 30f * dens) }
                        }
                        kick()
                    } else if (moved) {
                        val touched = sweep(e.x, e.y, vx, vy)
                        if (touched > 0 && speed > 250f) {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastRustle > 110) {
                                lastRustle = now
                                fx.rustle(speed * 0.7f)
                            }
                            puff((e.x - panX) / zoom, (e.y - panY) / zoom, 2, min(speed, 600f) * 0.14f)
                        }
                        kick()
                    }
                    lastX = e.x; lastY = e.y; lastT = e.eventTime
                }
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                val wasHeld = heldPiece
                release()
                if (!moved && !multi && e.eventTime - downT < 350) wasHeld?.let { onOpen?.invoke(it.item.id) }
                if (zoom < 1.03f) { zoom = 1f; panX = 0f; panY = 0f; invalidate() }
            }
            MotionEvent.ACTION_CANCEL -> {
                touching = false
                release()
            }
        }
        return true
    }
}
