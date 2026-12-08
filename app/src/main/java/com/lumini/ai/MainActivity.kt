package com.lumini.ai

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 7, 23)
        window.navigationBarColor = Color.rgb(12, 7, 23)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(Color.rgb(12, 7, 23))
        }
        val title = TextView(this).apply {
            text = "✦  LUMINI AI"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "حوّل أفكارك إلى صور جميلة"
            textSize = 17f
            setTextColor(Color.rgb(210, 190, 235))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        }
        root.addView(title, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        root.addView(subtitle, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        listOf("إنشاء صورة", "تعديل صورة", "تحسين صورة").forEach { label ->
            val button = Button(this).apply {
                text = label
                textSize = 17f
                setOnClickListener {
                    subtitle.text = "$label — قريبًا"
                }
            }
            val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 58).apply {
                bottomMargin = 14
            }
            root.addView(button, params)
        }
        setContentView(root)
    }
}
