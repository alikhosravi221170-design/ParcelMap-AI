package com.parcelmapai

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var nameInput: EditText
    private lateinit var utmInput: EditText
    private lateinit var imageView: ImageView
    private lateinit var pointSpinner: Spinner

    private var imageUri: Uri? = null
    private var pointsArray = JSONArray()
    private var selectedPoint = 0
    private var sampleSize = 1

    private val pointsFile by lazy {
        File(filesDir, "control_points.json")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadPoints()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        val scroll = ScrollView(this)

        val title = TextView(this).apply {
            text = "ParcelMap AI"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 20)
        }

        info = TextView(this).apply {
            text = "سامانه ژئورفرنس و نقشه‌برداری هوشمند"
            textSize = 16f
            setPadding(0, 10, 0, 16)
        }

        val photoButton = Button(this).apply {
            text = "انتخاب عکس هوایی"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                startActivityForResult(intent, 100)
            }
        }

        imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setBackgroundColor(0xFFEAEAEA.toInt())
            contentDescription = "عکس هوایی"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(420)
            )
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    markPoint(event.x, event.y)
                    true
                } else {
                    true
                }
            }
        }

        val pointTitle = TextView(this).apply {
            text = "انتخاب نقطه‌ای که می‌خواهی روی عکس مشخص کنی:"
            textSize = 16f
            setPadding(0, 18, 0, 8)
        }

        pointSpinner = Spinner(this)

        nameInput = EditText(this).apply {
            hint = "نام نقطه کنترل"
            textSize = 16f
        }

        utmInput = EditText(this).apply {
            hint = "مختصات UTM: X,Y"
            textSize = 16f
        }

        val addButton = Button(this).apply {
            text = "ثبت نقطه کنترل جدید"
            setOnClickListener { savePoint() }
        }

        val saveButton = Button(this).apply {
            text = "ذخیره پروژه"
            setOnClickListener {
                savePoints()
                info.text = "اطلاعات نقاط در حافظه برنامه ذخیره شد."
            }
        }

        content.addView(title)
        content.addView(info)
        content.addView(photoButton)
        content.addView(imageView)
        content.addView(pointTitle)
        content.addView(pointSpinner)
        content.addView(nameInput)
        content.addView(utmInput)
        content.addView(addButton)
        content.addView(saveButton)

        scroll.addView(content)
        setContentView(scroll)

        refreshPointList()
        restoreImage()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun loadPoints() {
        pointsArray = if (pointsFile.exists()) {
            try {
                JSONArray(pointsFile.readText())
            } catch (e: Exception) {
                JSONArray()
            }
        } else {
            JSONArray()
        }
    }

    private fun savePoints() {
        pointsFile.writeText(pointsArray.toString(2))
    }

    private fun savePoint() {
        val name = nameInput.text.toString().trim()
        val utm = utmInput.text.toString().trim()

        if (name.isEmpty() || utm.isEmpty()) {
            info.text = "نام نقطه و مختصات UTM را وارد کن."
            return
        }

        val values = utm.split(",")
        if (values.size != 2 ||
            values[0].trim().toDoubleOrNull() == null ||
            values[1].trim().toDoubleOrNull() == null
        ) {
            info.text = "مختصات را به شکل X,Y وارد کن."
            return
        }

        val point = JSONObject().apply {
            put("name", name)
            put("utm", utm)
        }

        pointsArray.put(point)
        savePoints()

        nameInput.text.clear()
        utmInput.text.clear()

        refreshPointList()
        pointSpinner.setSelection(pointsArray.length() - 1)

        info.text = "نقطه جدید ثبت شد. حالا آن را از فهرست انتخاب کن و روی عکس لمس کن."
    }

    private fun refreshPointList() {
        val names = ArrayList<String>()

        for (i in 0 until pointsArray.length()) {
            val point = pointsArray.getJSONObject(i)
            val name = point.optString("name", "نقطه ${i + 1}")
            val pixel = if (point.has("pixelX")) " — محل عکس ثبت شده" else " — محل عکس ثبت نشده"
            names.add(name + pixel)
        }

        if (names.isEmpty()) {
            names.add("هنوز نقطه‌ای ثبت نشده است")
        }

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            names
        )
        adapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )
        pointSpinner.adapter = adapter

        pointSpinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    selectedPoint = position
                    if (position < pointsArray.length()) {
                        val p = pointsArray.getJSONObject(position)
                        info.text = "نقطه انتخاب‌شده: ${p.optString("name")}"
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
    }

    private fun markPoint(touchX: Float, touchY: Float) {
        if (imageView.drawable == null) {
            info.text = "ابتدا عکس هوایی را انتخاب کن."
            return
        }

        if (selectedPoint !in 0 until pointsArray.length()) {
            info.text = "ابتدا یک نقطه کنترل ثبت و انتخاب کن."
            return
        }

        val inverse = Matrix()
        if (!imageView.imageMatrix.invert(inverse)) {
            info.text = "امکان محاسبه محل لمس وجود ندارد."
            return
        }

        val coords = floatArrayOf(touchX, touchY)
        inverse.mapPoints(coords)

        val bitmapX = coords[0]
        val bitmapY = coords[1]

        val drawable = imageView.drawable
        if (bitmapX < 0 || bitmapY < 0 ||
            bitmapX >= drawable.intrinsicWidth ||
            bitmapY >= drawable.intrinsicHeight
        ) {
            info.text = "روی محدوده خود عکس لمس کن، نه بیرون آن."
            return
        }

        val originalX = (bitmapX * sampleSize).toLong()
        val originalY = (bitmapY * sampleSize).toLong()

        val point = pointsArray.getJSONObject(selectedPoint)
        point.put("pixelX", originalX)
        point.put("pixelY", originalY)

        savePoints()
        refreshPointList()
        pointSpinner.setSelection(selectedPoint)

        info.text =
            "محل تصویری نقطه ${point.optString("name")} ثبت شد.\n" +
            "Pixel X = $originalX\nPixel Y = $originalY"
    }

    private fun restoreImage() {
        val saved = getPreferences(MODE_PRIVATE)
            .getString("image_uri", null)

        if (saved != null) {
            try {
                imageUri = Uri.parse(saved)
                displayImage(imageUri!!)
            } catch (e: Exception) {
                info.text = "برای نمایش عکس ذخیره‌شده، دوباره آن را انتخاب کن."
            }
        }
    }

    private fun displayImage(uri: Uri) {
        try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            contentResolver.openInputStream(uri).use {
                BitmapFactory.decodeStream(it, null, bounds)
            }

            sampleSize = 1
            while (
                bounds.outWidth / sampleSize > 2500 ||
                bounds.outHeight / sampleSize > 2500
            ) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }

            val bitmap: Bitmap = contentResolver.openInputStream(uri).use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: throw Exception("تصویر قابل خواندن نیست")

            imageView.setImageBitmap(bitmap)
            info.text =
                "عکس بارگذاری شد. یک نقطه را از فهرست انتخاب کن و محل آن را روی عکس لمس کن."
        } catch (e: Exception) {
            info.text = "خطا در باز کردن عکس: ${e.message}"
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 100 && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}

                imageUri = uri
                getPreferences(MODE_PRIVATE)
                    .edit()
                    .putString("image_uri", uri.toString())
                    .apply()

                displayImage(uri)
            }
        }
    }
}
