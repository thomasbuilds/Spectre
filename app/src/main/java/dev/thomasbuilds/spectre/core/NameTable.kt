package dev.thomasbuilds.spectre.core

import android.content.Context

/** The tables come from .github/scripts/vendor-lists.py. */
internal fun Context.nameTable(asset: String): Map<String, String> {
  val interned = HashMap<String, String>()

  return assets.open(asset).bufferedReader().useLines { lines ->
    lines.associate { line ->
      val name = line.substringAfter('\t')
      line.substringBefore('\t') to interned.getOrPut(name) { name }
    }
  }
}
