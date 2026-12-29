package com.socialhub.light

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

/**
 * Social Hub Light: a swipeable picture tour of the full Social Hub app. It has none of
 * Social Hub's features; the only thing it opens is the full app's store page.
 */
class MainActivity : AppCompatActivity() {

    private val slides = Tour.slides
    private lateinit var pager: ViewPager2
    private lateinit var glow: GlowView
    private lateinit var dots: DotsView
    private lateinit var skip: TextView
    private lateinit var next: TextView
    private lateinit var viewer: View
    private lateinit var content: ViewGroup

    /** The enlarged picture and its description, or null when none is open. */
    private var enlarged: Pair<Int, Int>? = null

    /** What a keyboard had selected before the picture opened. */
    private var focusBefore: View? = null

    /** Back closes the enlarged picture, then steps back a slide, then leaves the app. */
    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (viewer.visibility == View.VISIBLE) closePicture() else pager.currentItem -= 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContentView(R.layout.activity_main)

        pager = findViewById(R.id.pager)
        glow = findViewById(R.id.glow)
        dots = findViewById(R.id.dots)
        skip = findViewById(R.id.btn_skip)
        next = findViewById(R.id.btn_next)
        viewer = findViewById(R.id.viewer)
        content = findViewById(R.id.content)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            for (view in listOf(content, viewer)) {
                view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            }
            insets
        }

        pager.adapter = SlideAdapter(slides, ::openPicture, ::openStore)
        pager.offscreenPageLimit = 1
        pager.setPageTransformer { page, position ->
            page.findViewById<PhoneStage>(R.id.stage)?.drift = position.coerceIn(-1f, 1f)
        }
        dots.count = slides.size
        if (!dotsFit()) dots.visibility = View.GONE
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(position: Int, offset: Float, offsetPixels: Int) {
                dots.setPosition(position + offset)
                val from = slides[position].glow
                val to = slides[minOf(position + 1, slides.lastIndex)].glow
                glow.setColors(
                    ColorUtils.blendARGB(from[0], to[0], offset),
                    ColorUtils.blendARGB(from[1], to[1], offset),
                )
            }

            override fun onPageSelected(position: Int) = updateControls(position)
        })

        next.markAsButton()
        skip.markAsButton()
        next.setOnClickListener { pager.currentItem += 1 }
        skip.setOnClickListener {
            val last = slides.lastIndex
            pager.setCurrentItem(if (pager.currentItem == last) 0 else last, false)
        }
        viewer.setOnClickListener { closePicture() }
        findViewById<View>(R.id.viewer_close).setOnClickListener { closePicture() }
        onBackPressedDispatcher.addCallback(this, back)
        updateControls(pager.currentItem)
        savedInstanceState?.let(::restorePicture)
    }

    // Where the current swipe started, how far it got, and the slide it started on.
    private var swipeX = 0f
    private var swipeY = 0f
    private var swipeFar = 0f
    private var swipePage = -1

    /**
     * On a busy phone the pager can miss the start of a quick swipe, measure it as too short and
     * spring back. Measure quick swipes here from the first touch, and finish any the pager dropped.
     */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val handled = super.dispatchTouchEvent(event)
        val dx = event.x - swipeX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = event.x
                swipeY = event.y
                swipeFar = 0f
                swipePage = if (viewer.visibility == View.VISIBLE) -1 else pager.currentItem
            }
            MotionEvent.ACTION_MOVE -> if (abs(dx) > abs(swipeFar)) swipeFar = dx
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> swipePage = -1
            MotionEvent.ACTION_UP -> {
                val quick = event.eventTime - event.downTime < 500
                val sideways = abs(dx) > pager.width * 0.25f && abs(dx) > 2 * abs(event.y - swipeY)
                val turnedBack = abs(swipeFar - dx) > pager.width * 0.05f && abs(swipeFar) > abs(dx)
                val from = swipePage
                if (from >= 0 && quick && sideways && !turnedBack) {
                    val forward = (dx < 0) != (pager.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                    val to = (if (forward) from + 1 else from - 1).coerceIn(0, slides.lastIndex)
                    pager.post { if (pager.currentItem == from) pager.currentItem = to }
                }
            }
        }
        return handled
    }

    /** On a narrow phone, or with large text, the buttons need the dots' room. */
    private fun dotsFit(): Boolean {
        val screen = resources.configuration
        if (screen.fontScale > 1.3f && screen.screenWidthDp < 480) return false
        dots.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val label = listOf(R.string.start, R.string.next).maxOf { next.paint.measureText(getString(it)) }
        val button = label + next.paddingLeft + next.paddingRight
        val row = (screen.screenWidthDp - 2 * 16) * resources.displayMetrics.density
        return 2 * button + dots.measuredWidth <= row
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        enlarged?.let { (picture, description) ->
            outState.putInt(PICTURE, picture)
            outState.putInt(DESCRIPTION, description)
        }
    }

    /** Turning the phone rebuilds the screen, so open the enlarged picture again. */
    private fun restorePicture(state: Bundle) {
        val picture = state.getInt(PICTURE)
        val description = state.getInt(DESCRIPTION)
        val known = slides.any {
            it is Slide.Shot && it.description == description && (it.front == picture || it.back == picture)
        }
        if (known) openPicture(picture, description)
    }

    private fun updateControls(position: Int) {
        val last = position == slides.lastIndex
        next.visibility = if (last) View.INVISIBLE else View.VISIBLE
        next.setText(if (position == 0) R.string.start else R.string.next)
        skip.setText(if (last) R.string.start_over else R.string.skip)
        dots.contentDescription = getString(R.string.slide_position, position + 1, slides.size)
        updateBack(position)
    }

    private fun updateBack(position: Int = pager.currentItem) {
        back.isEnabled = viewer.visibility == View.VISIBLE || position > 0
    }

    private fun openPicture(picture: Int, description: Int) {
        enlarged = picture to description
        findViewById<ImageView>(R.id.viewer_image).apply {
            setImageDrawable(null)
            Pictures.load(this@MainActivity, picture) { if (enlarged?.first == picture) setImageBitmap(it) }
            contentDescription = getString(description)
        }
        content.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        viewer.alpha = 0f
        viewer.visibility = View.VISIBLE
        viewer.animate().alpha(1f).setDuration(180).start()
        // Keep a keyboard on the picture, not on the slide hidden behind it.
        focusBefore = currentFocus
        content.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        findViewById<View>(R.id.viewer_close).requestFocus()
        updateBack()
    }

    private fun closePicture() {
        enlarged = null
        viewer.animate().cancel()
        content.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        focusBefore?.requestFocus()
        focusBefore = null
        viewer.visibility = View.GONE
        findViewById<ImageView>(R.id.viewer_image).setImageDrawable(null)
        content.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        updateBack()
    }

    private fun openStore() {
        val id = Tour.FULL_APP_PACKAGE
        for (link in listOf("market://details?id=$id", "https://play.google.com/store/apps/details?id=$id")) {
            try {
                // Its own task, so reopening Light shows the tour and not the store page.
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                // No store app on this phone: try the website, then give up politely.
            } catch (_: SecurityException) {
                // An app claims the link but won't let others open it: same again.
            }
        }
        Toast.makeText(this, R.string.no_store, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val PICTURE = "picture"
        const val DESCRIPTION = "description"
    }
}
