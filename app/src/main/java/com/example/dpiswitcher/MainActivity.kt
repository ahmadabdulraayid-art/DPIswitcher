package com.example.dpiswitcher

import android.content.Context
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.lsposed.hiddenapibypass.HiddenApiBypass

class MainActivity : AppCompatActivity() {

    private val prefs by lazy { getSharedPreferences("dpi", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HiddenApiBypass.addHiddenApiExemptions("")

        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val info = TextView(this).apply {
            textSize = 18f
            text = "DPI sekarang: ${resources.displayMetrics.densityDpi}"
        }

        fun makeField(key: String, default: Int) = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "DPI"
            setText(prefs.getInt(key, default).toString())
        }

        val dpi1 = makeField("dpi1", 420)
        val dpi2 = makeField("dpi2", 320)

        fun applyDpi(key: String, input: EditText) {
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

        val btn1 = Button(this).apply {
            text = "Terapkan DPI 1"
            setOnClickListener { applyDpi("dpi1", dpi1) }
        }
        val btn2 = Button(this).apply {
            text = "Terapkan DPI 2"
            setOnClickListener { applyDpi("dpi2", dpi2) }
        }
        val reset = Button(this).apply {
            text = "Reset ke bawaan"
            setOnClickListener {
                runCatching { resetDensity() }
                    .onSuccess { toast("DPI direset") }
                    .onFailure { toast("Gagal reset") }
            }
        }

        listOf(info, dpi1, btn1, dpi2, btn2, reset).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun windowManager(): Any {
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
        m.invoke(windowManager(), 0, dpi, userId())
    }

    private fun resetDensity() {
        val m = Class.forName("android.view.IWindowManager").getMethod(
            "clearForcedDisplayDensityForUser",
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
        m.invoke(windowManager(), 0, userId())
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
