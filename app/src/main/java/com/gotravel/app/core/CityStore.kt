package com.gotravel.app.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object CityStore {

    data class CustomCity(val name: String, val lat: Double, val lng: Double)

    private const val PREF = "custom_cities"
    private const val KEY = "list"

    fun load(context: Context): List<CustomCity> = runCatching {
        val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            CustomCity(o.getString("name"), o.getDouble("lat"), o.getDouble("lng"))
        }
    }.getOrDefault(emptyList())

    fun add(context: Context, name: String, lat: Double, lng: Double) {
        val list = load(context).filter { it.name != name } + CustomCity(name, lat, lng)
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("name", it.name)
                    .put("lat", it.lat)
                    .put("lng", it.lng)
            )
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun find(context: Context, name: String): CustomCity? =
        load(context).firstOrNull { it.name == name }
}
