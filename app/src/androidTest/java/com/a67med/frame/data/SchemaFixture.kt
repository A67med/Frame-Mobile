// SPDX-License-Identifier: AGPL-3.0-or-later
package com.a67med.frame.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** A database as an earlier app version created it, rebuilt from that version's exported Room schema. */
internal class SchemaFixture private constructor(database: String, val version: Int) {
  class Column(val name: String, val affinity: String)

  private val entities: List<JSONObject> =
    InstrumentationRegistry.getInstrumentation().context.assets
      .open("$database/$version.json").bufferedReader().use { JSONObject(it.readText()) }
      .getJSONObject("database").getJSONArray("entities").objects()

  val tables: Map<String, List<Column>> = entities.associate { entity ->
    entity.getString("tableName") to
      entity.getJSONArray("fields").objects().map { Column(it.getString("columnName"), it.getString("affinity")) }
  }

  fun create(file: File): SQLiteDatabase {
    file.parentFile?.mkdirs()
    val db = SQLiteDatabase.openOrCreateDatabase(file, null)
    for (entity in entities) {
      fun run(sql: String) = db.execSQL(sql.replace("$" + "{TABLE_NAME}", entity.getString("tableName")))
      run(entity.getString("createSql"))
      entity.optJSONArray("indices")?.objects()?.forEach { run(it.getString("createSql")) }
    }
    db.version = version
    return db
  }

  /** One row per table with every column filled. Every id is 1, so the rows also reference each other. */
  fun fill(db: SQLiteDatabase) {
    for ((table, columns) in tables) {
      db.execSQL(
        "INSERT INTO `$table` (${columns.joinToString { "`${it.name}`" }}) VALUES (${columns.joinToString { "?" }})",
        columns.map(::sampleValue).toTypedArray(),
      )
    }
  }

  companion object {
    fun frame(version: Int) = SchemaFixture("com.a67med.frame.data.FrameDatabase", version)

    fun mpvRx(version: Int) = SchemaFixture("app.gyrolet.mpvrx.database.MpvRxDatabase", version)

    fun versions(database: String): List<Int> =
      InstrumentationRegistry.getInstrumentation().context.assets.list(database).orEmpty()
        .map { it.removeSuffix(".json").toInt() }.sorted()

    fun sampleValue(column: Column): Any = when (column.affinity) {
      "INTEGER" -> 1L
      "REAL" -> 2.5
      else -> "saved ${column.name}"
    }

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
  }
}
