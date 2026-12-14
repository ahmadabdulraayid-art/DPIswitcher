package com.example.dpiswitcher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.text.InputType
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("dpi", Context.MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var stage: FrameLayout
    private lateinit var videoView: TextureView
    private var player: MediaPlayer? = null
    private var videoW = 0
    private var videoH = 0
    private var snapshot: Bitmap? = null
    private val glasses = mutableListOf<GlassDrawable>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HiddenApiBypass.addHiddenApiExemptions("")
        supportActionBar?.hide()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val bars = WindowInsetsControllerCompat(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false

        buildUi()
        handler.post(snapshotTick)
    }

    override fun onResume() {
        super.onResume()
        runCatching { player?.start() }
    }

    override fun onPause() {
        runCatching { player?.pause() }
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopVideo()
        super.onDestroy()
    }

    // ---------- Tampilan ----------

    private fun buildUi() {
        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        val wc = ViewGroup.LayoutParams.WRAP_CONTENT

        stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        videoView = TextureView(this)
        stage.addView(videoView, FrameLayout.LayoutParams(mp, mp, Gravity.CENTER))
        videoView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                startVideo(Surface(st))
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                stopVideo()
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        stage.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) fitVideo()
        }

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stage.addView(column, FrameLayout.LayoutParams(mp, mp))

        // Bar judul: frosted, tembus pandang, lebih gelap
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        topBar.background = glass(topBar, Color.argb(150, 0, 0, 0), 0)
        val logo = ImageView(this).apply { setImageResource(R.drawable.ic_launcher_fg) }
        topBar.addView(logo, LinearLayout.LayoutParams(dp(44), dp(44)))
        topBar.addView(TextView(this).apply {
            text = "DPI Switcher"
            textSize = 20f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(8), 0, 0, 0)
        })
        column.addView(topBar, LinearLayout.LayoutParams(mp, wc))

        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        column.addView(ScrollView(this).apply { addView(form) }, LinearLayout.LayoutParams(mp, 0, 1f))

        fun add(v: View, topDp: Int = 12) {
            form.addView(v, LinearLayout.LayoutParams(mp, wc).apply { topMargin = dp(topDp) })
        }

        fun makeField(key: String, default: Int): EditText {
            val e = EditText(this)
            e.inputType = InputType.TYPE_CLASS_NUMBER
            e.hint = "DPI"
            e.setHintTextColor(Color.argb(150, 255, 255, 255))
            e.setTextColor(Color.WHITE)
            e.textSize = 18f
            e.setPadding(dp(16), dp(14), dp(16), dp(14))
            e.setText(prefs.getInt(key, default).toString())
            e.background = glass(e, Color.argb(50, 255, 255, 255), 16)
            return e
        }

        fun makeButton(label: String, action: () -> Unit): Button {
            val b = Button(this)
            b.text = label
            b.transformationMethod = null
            b.textSize = 17f
            b.setTextColor(Color.WHITE)
            b.setPadding(dp(16), dp(14), dp(16), dp(14))
            b.background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(70, 255, 255, 255)),
                glass(b, Color.argb(70, 255, 255, 255), 16),
                null
            )
            b.setOnClickListener { action() }
            return b
        }

        val info = TextView(this).apply {
            text = "DPI sekarang: ${resources.displayMetrics.densityDpi}"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        info.background = glass(info, Color.argb(60, 255, 255, 255), 16)

        val dpi1 = makeField("dpi1", 420)
        val dpi2 = makeField("dpi2", 320)

        add(info, 0)
        add(dpi1, 20)
        add(makeButton("Terapkan DPI 1") { applyDpi("dpi1", dpi1) }, 8)
        add(dpi2, 20)
        add(makeButton("Terapkan DPI 2") { applyDpi("dpi2", dpi2) }, 8)
        add(makeButton("Reset ke bawaan") { resetDpi() }, 20)

        ViewCompat.setOnApplyWindowInsetsListener(stage) { _, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topBar.setPadding(dp(16), sys.top + dp(12), dp(16), dp(12))
            form.setPadding(dp(20), dp(20), dp(20), dp(20) + sys.bottom)
            insets
        }

        setContentView(stage)
    }

    // ---------- Video latar ----------

    private fun startVideo(surface: Surface) {
        stopVideo()
        runCatching {
            val mp = MediaPlayer()
            assets.openFd("bg.mp4").use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setSurface(surface)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoW = w
                videoH = h
                fitVideo()
            }
            mp.setOnPreparedListener { it.start() }
            mp.prepareAsync()
            player = mp
        }
    }

    private fun stopVideo() {
        runCatching { player?.release() }
        player = null
    }

    // Layar vertikal: video dipotong memenuhi layar. Layar horizontal: video tampil utuh.
    private fun fitVideo() {
        val sw = stage.width
        val sh = stage.height
        if (videoW == 0 || videoH == 0 || sw == 0 || sh == 0) return
        val sx = sw.toFloat() / videoW
        val sy = sh.toFloat() / videoH
        val scale = if (sh >= sw) max(sx, sy) else min(sx, sy)
        videoView.layoutParams = FrameLayout.LayoutParams(
            (videoW * scale).roundToInt(),
            (videoH * scale).roundToInt(),
            Gravity.CENTER
        )
    }

    // Foto kecil dari video dipakai sebagai latar buram di balik panel kaca
    private val snapshotTick = object : Runnable {
        override fun run() {
            if (videoView.isAvailable && videoW > 0 && videoH > 0) {
                runCatching {
                    val bw = 32
                    val bh = max(2, (bw.toFloat() * videoH / videoW).roundToInt())
                    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    videoView.getBitmap(bmp)
                    snapshot = bmp
                    glasses.forEach { it.invalidateSelf() }
                }
            }
            handler.postDelayed(this, 90)
        }
    }

    private fun glass(host: View, tint: Int, radiusDp: Int): GlassDrawable {
        val g = GlassDrawable(host, tint, dp(radiusDp).toFloat())
        glasses.add(g)
        return g
    }

    private inner class GlassDrawable(
        private val host: View,
        private val tint: Int,
        private val radius: Float
    ) : Drawable() {
        private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint }
        private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
            color = Color.argb(70, 255, 255, 255)
        }
        private val matrix = Matrix()
        private val rect = RectF()
        private val hostPos = IntArray(2)
        private val videoPos = IntArray(2)

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            val bmp = snapshot
            if (bmp != null && videoView.width > 0 && videoView.height > 0) {
                host.getLocationOnScreen(hostPos)
                videoView.getLocationOnScreen(videoPos)
                matrix.setScale(
                    videoView.width.toFloat() / bmp.width,
                    videoView.height.toFloat() / bmp.height
                )
                matrix.postTranslate(
                    (videoPos[0] - hostPos[0]).toFloat(),
                    (videoPos[1] - hostPos[1]).toFloat()
                )
                val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                shader.setLocalMatrix(matrix)
                blurPaint.shader = shader
                canvas.drawRoundRect(rect, radius, radius, blurPaint)
            }
            canvas.drawRoundRect(rect, radius, radius, tintPaint)
            rect.inset(edgePaint.strokeWidth / 2, edgePaint.strokeWidth / 2)
            canvas.drawRoundRect(rect, radius, radius, edgePaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    // ---------- Ubah DPI ----------

    private fun applyDpi(key: String, input: EditText) {
        val value = input.text.toString().toIntOrNull()
        if (value == null || value !in 120..800) {
            toast("Isi DPI antara 120 - 800")
            return
        }
        prefs.edit().putInt(key, value).apply()
        runCatching { setDensity(value) }
            .onSuccess { toast("DPI diubah ke $value") }
            .onFailure { toast("Gagal: izin WRITE_SECURE_SETTINGS belum diberikan?") }
    }

    private fun resetDpi() {
        runCatching { resetDensity() }
            .onSuccess { toast("DPI direset") }
            .onFailure { toast("Gagal reset") }
    }

    private fun serviceWindowManager(): Any {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java)
            .invoke(null, "window") as IBinder
        val stub = Class.forName("android.view.IWindowManager\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    private fun userId() = Process.myUid() / 100000

    private fun setDensity(dpi: Int) {
        val m = Class.forName("android.view.IWindowManager").getMethod(
            "setForcedDisplayDensityForUser",
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
        m.invoke(serviceWindowManager(), 0, dpi, userId())
    }

    private fun resetDensity() {
        val m = Class.forName("android.view.IWindowManager").getMethod(
            "clearForcedDisplayDensityForUser",
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
        m.invoke(serviceWindowManager(), 0, userId())
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
