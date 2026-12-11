package com.towerfinder.libya

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var map: MapView
    private lateinit var status: TextView
    private var currentPoint: GeoPoint? = null
    private val prefs by lazy { getSharedPreferences("towers", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = TextView(this).apply {
            text = "Tower Finder Libya | ليبيانا والمدار"
            textSize = 17f
            setPadding(14, 12, 14, 12)
        }
        val buttons = LinearLayout(this)
        val myLocation = Button(this).apply { text = "موقعي" }
        val addTower = Button(this).apply { text = "إضافة برج" }
        buttons.addView(myLocation, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(addTower, LinearLayout.LayoutParams(0, -2, 1f))
        map = MapView(this).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(7.0)
            controller.setCenter(GeoPoint(32.0, 13.0))
        }
        root.addView(status)
        root.addView(buttons)
        root.addView(map, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        loadSavedTowers()
        myLocation.setOnClickListener { locateMe() }
        addTower.setOnClickListener {
            val p = currentPoint
            if (p == null) {
                Toast.makeText(this, "حدد موقعك أولاً أو اضغط مطولاً على الخريطة", Toast.LENGTH_LONG).show()
            } else chooseNetwork(p)
        }

        val events = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?) = false
            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null) chooseNetwork(p)
                return true
            }
        }
        map.overlays.add(MapEventsOverlay(events))
    }

    private fun locateMe() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 10)
            return
        }
        try {
            val lm = getSystemService(LOCATION_SERVICE) as LocationManager
            val last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (last != null) showLocation(last)
            val provider = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            lm.requestSingleUpdate(provider, object : LocationListener {
                override fun onLocationChanged(location: Location) = showLocation(location)
                @Deprecated("Deprecated") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }, mainLooper)
            status.text = "جاري تحديد موقعك..."
        } catch (e: Exception) {
            Toast.makeText(this, "تعذر تحديد الموقع. تأكد من تشغيل GPS", Toast.LENGTH_LONG).show()
        }
    }

    private fun showLocation(location: Location) {
        val p = GeoPoint(location.latitude, location.longitude)
        currentPoint = p
        map.controller.animateTo(p)
        map.controller.setZoom(15.0)
        status.text = "موقعك: %.5f, %.5f".format(location.latitude, location.longitude)
        val marker = Marker(map).apply {
            position = p
            title = "موقعي الحالي"
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        map.overlays.removeAll { it is Marker && it.title == "موقعي الحالي" }
        map.overlays.add(marker)
        map.invalidate()
    }

    private fun chooseNetwork(p: GeoPoint) {
        AlertDialog.Builder(this)
            .setTitle("اختر الشبكة")
            .setItems(arrayOf("ليبيانا", "المدار")) { _, which ->
                val network = if (which == 0) "ليبيانا" else "المدار"
                addTower(p, network)
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun addTower(p: GeoPoint, network: String) {
        val marker = Marker(map).apply {
            position = p
            title = "برج $network"
            snippet = "إحداثيات: %.5f, %.5f".format(p.latitude, p.longitude)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        map.overlays.add(marker)
        val arr = JSONArray(prefs.getString("items", "[]"))
        arr.put(JSONObject().put("lat", p.latitude).put("lon", p.longitude).put("network", network))
        prefs.edit().putString("items", arr.toString()).apply()
        map.invalidate()
        Toast.makeText(this, "تمت إضافة البرج على هذا الهاتف", Toast.LENGTH_SHORT).show()
    }

    private fun loadSavedTowers() {
        try {
            val arr = JSONArray(prefs.getString("items", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val p = GeoPoint(o.getDouble("lat"), o.getDouble("lon"))
                val network = o.getString("network")
                map.overlays.add(Marker(map).apply {
                    position = p
                    title = "برج $network"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
            }
        } catch (_: Exception) {}
        map.invalidate()
    }

    override fun onResume() { super.onResume(); if (::map.isInitialized) map.onResume() }
    override fun onPause() { if (::map.isInitialized) map.onPause(); super.onPause() }
}
