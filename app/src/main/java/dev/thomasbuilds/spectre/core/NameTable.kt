package dev.thomasbuilds.spectre.core

import android.content.Context

/** Reads a table that vendor-lists.py wrote: a hex number in capitals, a tab, and a name on each line. */
internal fun Context.nameTable(asset: String): Map<String, String> {
  // Many lines share a name, so each name is kept only once.
  val names = HashMap<String, String>()

  return assets.open(asset).bufferedReader().useLines { lines ->
    lines.associate { line ->
      val name = line.substringAfter('\t')
      line.substringBefore('\t') to names.getOrPut(name) { name }
    }
  }
}
