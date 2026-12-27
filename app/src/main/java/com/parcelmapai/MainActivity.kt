
package com.parcelmapai

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.graphics.*
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ScaleGestureDetector
import android.widget.*
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.min

class MainActivity : Activity() {

    private lateinit var info: TextView
    private lateinit var nameInput: EditText
    private lateinit var utmInput: EditText
    private lateinit var imageView: ImageView
    private lateinit var markerOverlay: MarkerOverlay
    private lateinit var pointSpinner: Spinner
    private lateinit var pointRows: LinearLayout
    private lateinit var scaleDetector: ScaleGestureDetector

    private var imageUri: Uri? = null
    private var pointsArray = JSONArray()
    private var selectedPoint = 0
    private var sampleSize = 1

    private var baseMatrix = Matrix()
    private var zoom = 1f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var gestureMoved = false
    private var touchSlop = 8

    private val pointsFile by lazy {
        File(filesDir, "control_points.json")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadPoints()
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }

        val scroll = ScrollView(this)

        val title = TextView(this).apply {
            text = "ParcelMap AI"
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 16)
        }

        info = TextView(this).apply {
            text = "سامانه ژئورفرنس و نقشه‌برداری هوشمند"
            textSize = 15f
            setPadding(0, 8, 0, 12)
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

        // بخش نمایش عکس و نشانگرها
        val imageFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                dp(420),
                1f
            )
            setBackgroundColor(0xFFEAEAEA.toInt())
        }

        imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.MATRIX
            adjustViewBounds = false
            setBackgroundColor(0xFFEAEAEA.toInt())
            contentDescription = "عکس هوایی"
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        markerOverlay = MarkerOverlay()

        imageFrame.addView(imageView)
        imageFrame.addView(
            markerOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        scaleDetector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {

                override fun onScaleBegin(
                    detector: ScaleGestureDetector
                ): Boolean {
                    gestureMoved = true
                    return true
                }

                override fun onScale(
                    detector: ScaleGestureDetector
                ): Boolean {
                    val newZoom =
                        (zoom * detector.scaleFactor).coerceIn(1f, 8f)

                    val factor = newZoom / zoom

                    if (newZoom <= 1.001f) {
                        resetZoom()
                    } else {
                        val matrix = Matrix(imageView.imageMatrix)
                        matrix.postScale(
                            factor,
                            factor,
                            detector.focusX,
                            detector.focusY
                        )
                        imageView.imageMatrix = matrix
                        zoom = newZoom
                    }

                    markerOverlay.invalidate()
                    return true
                }
            }
        )

        imageView.setOnTouchListener { view, event ->

            when (event.actionMasked) {

                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    gestureMoved = false
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    gestureMoved = true
                }

                MotionEvent.ACTION_MOVE -> {

                    if (event.pointerCount == 1) {

                        val dx = event.x - lastTouchX
                        val dy = event.y - lastTouchY

                        if (abs(dx) > touchSlop ||
                            abs(dy) > touchSlop
                        ) {
                            gestureMoved = true
                        }

                        if (zoom > 1.001f && gestureMoved) {
                            val matrix = Matrix(imageView.imageMatrix)
                            matrix.postTranslate(dx, dy)
                            imageView.imageMatrix = matrix
                            markerOverlay.invalidate()
                        }

                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                }

                MotionEvent.ACTION_UP -> {

                    if (!gestureMoved &&
                        !scaleDetector.isInProgress
                    ) {
                        markPoint(event.x, event.y)
                    }

                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    view.performClick()
                }

                MotionEvent.ACTION_CANCEL -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }

            scaleDetector.onTouchEvent(event)
            true
        }

        val zoomControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val zoomIn = Button(this).apply {
            text = "+"
            setOnClickListener { zoomAtCenter(1.5f) }
        }

        val zoomOut = Button(this).apply {
            text = "−"
            setOnClickListener { zoomAtCenter(1f / 1.5f) }
        }

        val resetButton = Button(this).apply {
            text = "بازنشانی زوم"
            setOnClickListener { resetZoom() }
        }

        zoomControls.addView(zoomIn)
        zoomControls.addView(zoomOut)
        zoomControls.addView(resetButton)

        // جدول نقاط در سمت راست عکس
        val imageAndTable = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(420)
            )
        }

        val tableContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                dp(145),
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xFFF1F1F1.toInt())
        }

        val tableTitle = TextView(this).apply {
            text = "نقاط کنترل"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 8)
        }

        val tableHelp = TextView(this).apply {
            text = "تیک = نمایش و نقطه ثابت"
            textSize = 11f
            gravity = Gravity.CENTER
        }

        pointRows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val tableScroll = ScrollView(this)
        tableScroll.addView(pointRows)

        tableContainer.addView(tableTitle)
        tableContainer.addView(tableHelp)
        tableContainer.addView(tableScroll)

        imageAndTable.addView(imageFrame)
        imageAndTable.addView(tableContainer)

        val pointTitle = TextView(this).apply {
            text = "نقطه‌ای را برای ثبت روی عکس انتخاب کن:"
            textSize = 15f
            setPadding(0, 16, 0, 6)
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
                info.text = "اطلاعات نقاط و وضعیت تیک‌ها ذخیره شد."
            }
        }

        content.addView(title)
        content.addView(info)
        content.addView(photoButton)
        content.addView(imageAndTable)
        content.addView(zoomControls)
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

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun loadPoints() {
        pointsArray = if (pointsFile.exists()) {
            try {
                JSONArray(pointsFile.readText())
            } catch (_: Exception) {
                JSONArray()
            }
        } else {
            JSONArray()
        }

        // نقاط قدیمی نیز به‌طور پیش‌فرض فعال می‌مانند.
        for (i in 0 until pointsArray.length()) {
            val p = pointsArray.getJSONObject(i)
            if (!p.has("fixed")) {
                p.put("fixed", true)
            }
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
            put("fixed", true)
        }

        pointsArray.put(point)

        savePoints()

        nameInput.text.clear()
        utmInput.text.clear()

        refreshPointList()
        pointSpinner.setSelection(pointsArray.length() - 1)

        updateMarkers()

        info.text =
            "نقطه جدید ثبت شد. آن را انتخاب کن و محلش را روی عکس لمس کن."
    }

    private fun refreshPointList() {

        val names = ArrayList<String>()

        for (i in 0 until pointsArray.length()) {

            val p = pointsArray.getJSONObject(i)
            val name = p.optString("name", "نقطه ${i + 1}")

            val pixel = if (p.has("pixelX") && p.has("pixelY")) {
                " — ثبت شده"
            } else {
                " — ثبت نشده"
            }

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
                        info.text =
                            "نقطه انتخاب‌شده: ${p.optString("name")}"
                    }
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {}
            }

        buildPointTable()
    }

    private fun buildPointTable() {

        pointRows.removeAllViews()

        for (i in 0 until pointsArray.length()) {

            val index = i
            val p = pointsArray.getJSONObject(i)

            val hasPixel =
                p.has("pixelX") && p.has("pixelY")

            val check = CheckBox(this).apply {

                text = p.optString("name", "نقطه ${i + 1}")
                textSize = 13f
                isChecked = p.optBoolean("fixed", true)
                isEnabled = hasPixel

                setOnCheckedChangeListener { _, checked ->

                    p.put("fixed", checked)

                    savePoints()
                    updateMarkers()

                    info.text = if (checked) {
                        "نقطه ${p.optString("name")} فعال شد و به مجموعه نقاط کنترل ثابت اضافه شد."
                    } else {
                        "نقطه ${p.optString("name")} غیرفعال شد و از مجموعه نقاط کنترل خارج شد."
                    }
                }
            }

            val status = TextView(this).apply {
                text = if (hasPixel) {
                    "محل عکس ثبت شده"
                } else {
                    "ابتدا روی عکس مشخص کن"
                }
                textSize = 10f
                setPadding(dp(22), 0, 0, dp(5))
            }

            pointRows.addView(check)
            pointRows.addView(status)

            val divider = View(this).apply {
                setBackgroundColor(0xFFCCCCCC.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(1)
                )
            }

            pointRows.addView(divider)
        }

        updateMarkers()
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
            info.text = "روی محدوده خود عکس لمس کن."
            return
        }

        val originalX = (bitmapX * sampleSize).toLong()
        val originalY = (bitmapY * sampleSize).toLong()

        val point = pointsArray.getJSONObject(selectedPoint)

        point.put("pixelX", originalX)
        point.put("pixelY", originalY)
        point.put("fixed", true)

        savePoints()
        refreshPointList()
        pointSpinner.setSelection(selectedPoint)

        info.text =
            "محل تصویری نقطه ${point.optString("name")} ثبت شد.\n" +
            "Pixel X = $originalX\nPixel Y = $originalY"

        updateMarkers()
    }

    private fun updateMarkers() {

        if (!::markerOverlay.isInitialized) return

        val markers = ArrayList<Pair<Float, Float>>()

        for (i in 0 until pointsArray.length()) {

            val p = pointsArray.getJSONObject(i)

            if (p.optBoolean("fixed", true) &&
                p.has("pixelX") &&
                p.has("pixelY")
            ) {
                val x = p.optLong("pixelX").toFloat() / sampleSize
                val y = p.optLong("pixelY").toFloat() / sampleSize

                markers.add(Pair(x, y))
            }
        }

        markerOverlay.setMarkers(markers)
    }

    private fun fitImageToView() {

        val drawable = imageView.drawable ?: return

        val viewWidth = imageView.width.toFloat()
        val viewHeight = imageView.height.toFloat()

        if (viewWidth <= 0f || viewHeight <= 0f) return

        val scale = min(
            viewWidth / drawable.intrinsicWidth,
            viewHeight / drawable.intrinsicHeight
        )

        val dx = (viewWidth - drawable.intrinsicWidth * scale) / 2f
        val dy = (viewHeight - drawable.intrinsicHeight * scale) / 2f

        baseMatrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }

        imageView.imageMatrix = Matrix(baseMatrix)
        zoom = 1f

        markerOverlay.invalidate()
    }

    private fun resetZoom() {

        imageView.imageMatrix = Matrix(baseMatrix)
        zoom = 1f
        markerOverlay.invalidate()
    }

    private fun zoomAtCenter(factor: Float) {

        if (imageView.drawable == null) {
            info.text = "ابتدا عکس هوایی را انتخاب کن."
            return
        }

        val newZoom = (zoom * factor).coerceIn(1f, 8f)
        val adjustedFactor = newZoom / zoom

        if (newZoom <= 1.001f) {
            resetZoom()
        } else {
            val matrix = Matrix(imageView.imageMatrix)

            matrix.postScale(
                adjustedFactor,
                adjustedFactor,
                imageView.width / 2f,
                imageView.height / 2f
            )

            imageView.imageMatrix = matrix
            zoom = newZoom
            markerOverlay.invalidate()
        }
    }

    private fun restoreImage() {

        val saved = getPreferences(MODE_PRIVATE)
            .getString("image_uri", null)

        if (saved != null) {
            try {
                imageUri = Uri.parse(saved)
                displayImage(imageUri!!)
            } catch (_: Exception) {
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

            val bitmap: Bitmap =
                contentResolver.openInputStream(uri).use {
                    BitmapFactory.decodeStream(it, null, options)
                } ?: throw Exception("تصویر قابل خواندن نیست")

            imageView.setImageBitmap(bitmap)

            imageView.post {
                fitImageToView()
                updateMarkers()
            }

            info.text =
                "عکس بارگذاری شد. با دو انگشت زوم کن؛ برای ثبت نقطه یک‌بار روی عکس لمس کن."

        } catch (e: Exception) {
            info.text = "خطا در باز کردن عکس: ${e.message}"
        }
    }

    // لایه رسم نشانگرهای نقاط فعال
    inner class MarkerOverlay : View(this@MainActivity) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        private var markers =
            ArrayList<Pair<Float, Float>>()

        fun setMarkers(
            newMarkers: ArrayList<Pair<Float, Float>>
        ) {
            markers = newMarkers
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val matrix = imageView.imageMatrix

            for (point in markers) {

                val coords = floatArrayOf(
                    point.first,
                    point.second
                )

                matrix.mapPoints(coords)

                val x = coords[0]
                val y = coords[1]

                paint.color = Color.RED
                paint.style = Paint.Style.FILL

                canvas.drawCircle(x, y, dp(7).toFloat(), paint)

                paint.color = Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2).toFloat()

                canvas.drawCircle(x, y, dp(7).toFloat(), paint)

                paint.color = Color.RED
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2).toFloat()

                canvas.drawLine(
                    x - dp(12), y,
                    x + dp(12), y,
                    paint
                )

                canvas.drawLine(
                    x, y - dp(12),
                    x, y + dp(12),
                    paint
                )

                paint.style = Paint.Style.FILL
            }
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
