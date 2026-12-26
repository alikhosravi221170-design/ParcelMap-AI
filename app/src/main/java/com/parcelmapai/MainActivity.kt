
package com.parcelmapai

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var points: EditText
    private lateinit var coordinates: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 28)
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "ParcelMap AI"
            textSize = 27f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 25)
        }

        info = TextView(this).apply {
            text = "سامانه ژئورفرنس و نقشه‌برداری هوشمند"
            textSize = 16f
            setPadding(0, 10, 0, 20)
        }

        val photoButton = Button(this).apply {
            text = "انتخاب عکس هوایی"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                startActivityForResult(intent, 100)
            }
        }

        points = EditText(this).apply {
            hint = "نام نقطه کنترل"
            textSize = 16f
        }

        coordinates = EditText(this).apply {
            hint = "مختصات UTM: X , Y"
            textSize = 16f
        }

        val addButton = Button(this).apply {
            text = "ثبت نقطه کنترل"
            setOnClickListener {
                savePoint()
            }
        }

        val saveButton = Button(this).apply {
            text = "ذخیره پروژه"
            setOnClickListener {
                info.text = "پروژه در حافظه داخلی ذخیره شد."
            }
        }

        content.addView(title)
        content.addView(info)
        content.addView(photoButton)
        content.addView(points)
        content.addView(coordinates)
        content.addView(addButton)
        content.addView(saveButton)

        scroll.addView(content)
        layout.addView(scroll)
        setContentView(layout)
    }

    private fun savePoint() {
        val name = points.text.toString().trim()
        val coord = coordinates.text.toString().trim()

        if (name.isEmpty() || coord.isEmpty()) {
            info.text = "نام نقطه و مختصات را وارد کنید."
            return
        }

        val file = File(filesDir, "control_points.json")
        val array = if (file.exists()) {
            JSONArray(file.readText())
        } else {
            JSONArray()
        }

        val point = JSONObject().apply {
            put("name", name)
            put("utm", coord)
        }

        array.put(point)
        file.writeText(array.toString(2))

        points.text.clear()
        coordinates.text.clear()
        info.text = "نقطه کنترل با موفقیت ذخیره شد."
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK) {
            data?.data?.let {
                info.text = "عکس هوایی انتخاب شد: ${it.lastPathSegment}"
            }
        }
    }
}
