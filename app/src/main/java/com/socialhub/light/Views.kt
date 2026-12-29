package com.socialhub.light

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Lets TalkBack announce a styled TextView as a button. */
fun View.markAsButton() {
    ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    })
}

/** A column that stops growing at a comfortable reading width and stays centred on tablets. */
class ColumnLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val maxColumn = resources.getDimensionPixelSize(R.dimen.column)
    private val side = resources.getDimensionPixelSize(R.dimen.side)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val padding = max(side, (MeasureSpec.getSize(widthMeasureSpec) - maxColumn) / 2)
        if (paddingLeft != padding) setPadding(padding, paddingTop, padding, paddingBottom)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}

/** The dark backdrop with two soft lights that change colour as the slides move. */
class GlowView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val base = ContextCompat.getColor(context, R.color.background)
    private var first = base
    private var second = base

    fun setColors(first: Int, second: Int) {
        if (first == this.first && second == this.second) return
        this.first = first
        this.second = second
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(base)
        val radius = max(width, height) * 0.62f
        light(canvas, width * 0.05f, height * 0.12f, radius, first, 0.42f)
        light(canvas, width * 1.0f, height * 0.85f, radius, second, 0.48f)
    }

    private fun light(canvas: Canvas, x: Float, y: Float, radius: Float, color: Int, strength: Float) {
        if (radius <= 0f) return
        paint.shader = RadialGradient(
            x, y, radius,
            intArrayOf(
                ColorUtils.setAlphaComponent(color, (255 * strength).toInt()),
                ColorUtils.setAlphaComponent(color, (255 * strength * 0.35f).toInt()),
                ColorUtils.setAlphaComponent(color, 0),
            ),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}

/** Progress dots. The current one stretches into a pill and follows the swipe. */
class DotsView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val on = ContextCompat.getColor(context, R.color.accent)
    private val off = 0x47FFFFFF
    private val dot = 6 * density
    private val gap = 5 * density
    private val stretch = 12 * density
    private var position = 0f

    var count = 0
        set(value) {
            field = value
            requestLayout()
        }

    fun setPosition(value: Float) {
        position = value
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wanted = count * dot + max(0, count - 1) * gap + stretch
        setMeasuredDimension(
            resolveSize(wanted.toInt() + 1, widthMeasureSpec),
            resolveSize((24 * density).toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        if (rtl) canvas.scale(-1f, 1f, width / 2f, height / 2f)
        var x = 0f
        val top = (height - dot) / 2
        for (i in 0 until count) {
            val near = (1f - abs(position - i)).coerceIn(0f, 1f)
            val w = dot + stretch * near
            paint.color = ColorUtils.blendARGB(off, on, near)
            canvas.drawRoundRect(x, top, x + w, top + dot, dot / 2, dot / 2, paint)
            x += w + gap
        }
    }
}

/**
 * Draws one or two screenshots inside simple phone frames. Pictures that are taller than the
 * space run off the bottom and fade out. Tapping one opens it full size. A frame stays dark for
 * the moment its picture takes to load.
 */
class PhoneStage(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private var pictures: List<Int> = emptyList()
    private var bitmaps = arrayOfNulls<Bitmap>(0)
    private val frames = mutableListOf<RectF>()
    private var show = 0.7f

    var onPictureTap: ((Int) -> Unit)? = null

    private val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#07060C") }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0x59FFFFFF
    }
    private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val clip = Path()
    private val inner = RectF()
    private val bezel = 6 * density

    /** Where the finger lifted, or null when the click came from a keyboard or TalkBack. */
    private var tap: PointF? = null

    /** Where the finger landed, and whether it has moved too far to be a tap. */
    private val landed = PointF()
    private var dragged = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    /** -1..1 while the page slides past; moves the two phones at slightly different speeds. */
    var drift = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            // The front phone is drawn last, so look for it first. A tap beside the phones opens
            // nothing; a click with no position opens the front one.
            val at = tap
            val index = if (at == null) 0 else frames.indices.firstOrNull { frames[it].contains(at.x, at.y) }
            index?.let(pictures::getOrNull)?.let { picture -> onPictureTap?.invoke(picture) }
        }
        ViewCompat.replaceAccessibilityAction(
            this, AccessibilityActionCompat.ACTION_CLICK, context.getString(R.string.enlarge), null,
        )
    }

    fun setPictures(front: Int, back: Int?, show: Float) {
        this.show = show
        val wanted = listOfNotNull(front, back)
        val loaded = arrayOfNulls<Bitmap>(wanted.size)
        pictures = wanted
        bitmaps = loaded
        wanted.forEachIndexed { i, id ->
            // If this page is reused for another slide first, the picture lands in the old array.
            Pictures.load(context, id) {
                loaded[i] = it
                invalidate()
            }
        }
        layoutFrames()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = layoutFrames()

    private fun layoutFrames() {
        frames.clear()
        if (width == 0 || height == 0 || pictures.isEmpty()) return
        val w = width.toFloat()
        val ratio = Pictures.ratio(context, pictures[0])
        if (pictures.size == 1) {
            val phone = min(min(w * 0.78f, 400 * density), height / (ratio * show))
            frames += frame((w - phone) / 2, 0f, phone, ratio)
        } else {
            val area = min(w, 760 * density)
            val front = min(area * 0.52f, height / (ratio * 0.8f))
            val behind = front * 0.88f
            val overlap = behind * 0.08f
            val left = (w - (front + behind - overlap)) / 2
            // Use spare height to step the second phone down, then centre the pair.
            val spare = max(0f, height - front * ratio)
            val step = max(20 * density, min(spare * 0.6f, 110 * density))
            val pairHeight = max(front * ratio, step + behind * ratio)
            val top = max(0f, height - pairHeight) * 0.4f
            frames += frame(left, top, front, ratio)
            frames += frame(left + front - overlap, top + step, behind, ratio)
        }
    }

    private fun frame(left: Float, top: Float, phone: Float, ratio: Float): RectF {
        val height = (phone - 2 * bezel) * ratio + 2 * bezel
        return RectF(left, top + density, left + phone, top + density + height)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            landed.set(event.x, event.y)
            dragged = false
        } else if (!dragged && hypot(event.x - landed.x, event.y - landed.y) > slop) {
            // A drag isn't a tap: tell the view to forget the press, so nothing opens.
            dragged = true
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.onTouchEvent(cancel)
            cancel.recycle()
        }
        if (dragged) {
            tap = null
            return true
        }
        tap = if (event.actionMasked == MotionEvent.ACTION_UP) PointF(event.x, event.y) else null
        val handled = super.onTouchEvent(event)
        // The click is posted, so forget the position only after it has run.
        if (tap != null) post { tap = null }
        return handled
    }

    override fun onDraw(canvas: Canvas) {
        if (frames.isEmpty()) return
        val bottom = height.toFloat()
        val cut = frames.any { it.bottom > bottom }
        val layer = if (cut) canvas.saveLayer(0f, 0f, width.toFloat(), bottom, null) else canvas.save()
        for (i in frames.indices.reversed()) {
            canvas.save()
            canvas.translate(drift * width * if (i == 0) 0.04f else 0.16f, 0f)
            drawPhone(canvas, frames[i], bitmaps[i])
            canvas.restore()
        }
        if (cut) {
            val fade = min(56 * density, bottom / 4)
            fadePaint.shader = LinearGradient(
                0f, bottom - fade, 0f, bottom, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, bottom - fade, width.toFloat(), bottom, fadePaint)
        }
        canvas.restoreToCount(layer)
    }

    private fun drawPhone(canvas: Canvas, frame: RectF, picture: Bitmap?) {
        val radius = frame.width() * 0.1f
        canvas.drawRoundRect(frame, radius, radius, framePaint)
        canvas.drawRoundRect(frame, radius, radius, edgePaint)
        if (picture == null) return
        inner.set(frame)
        inner.inset(bezel, bezel)
        clip.reset()
        clip.addRoundRect(inner, radius - bezel, radius - bezel, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawBitmap(picture, null, inner, picturePaint)
        canvas.restore()
    }
}

/**
 * Loads the bundled screenshots away from the main thread, so a swipe never waits for one, and
 * keeps recently used ones. Call it from the main thread.
 */
object Pictures {
    private val cache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 4 / 1024).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap) = value.allocationByteCount / 1024
    }
    private val ratios = HashMap<Int, Float>()
    private val loader = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** Runs [done] on the main thread: right away if the picture is in memory, otherwise once it loads. */
    fun load(context: Context, id: Int, done: (Bitmap) -> Unit) {
        cache.get(id)?.let { return done(it) }
        val resources = context.applicationContext.resources
        loader.execute {
            val bitmap = cache.get(id) ?: try {
                BitmapFactory.decodeResource(resources, id)?.also { cache.put(id, it) }
            } catch (_: OutOfMemoryError) {
                null // The frame stays dark, which beats closing the app.
            }
            if (bitmap != null) main.post { done(bitmap) }
        }
    }

    /** Height divided by width, read from the file's header without loading the picture. */
    fun ratio(context: Context, id: Int): Float = ratios.getOrPut(id) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, id, size)
        if (size.outWidth > 0) size.outHeight.toFloat() / size.outWidth else 2f
    }
}
