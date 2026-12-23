package dev.thomasbuilds.spectre.core

import android.content.Context

private const val LOCALLY_ADMINISTERED = 0x02
private const val MAC_HEX_LENGTH = 12
private val PREFIX_LENGTHS_LONGEST_FIRST = listOf(9, 7, 6)

class OuiLookup(
  context: Context
) {
  private val vendors by lazy { context.nameTable("oui.txt") }

  fun vendor(address: String): String? {
    val hex = address.filter { it.isLetterOrDigit() }.uppercase()
    if (hex.length < MAC_HEX_LENGTH || hex.take(2).toInt(16) and LOCALLY_ADMINISTERED != 0) return null
    return PREFIX_LENGTHS_LONGEST_FIRST.firstNotNullOfOrNull { vendors[hex.take(it)] }
  }
}
