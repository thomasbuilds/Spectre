package dev.thomasbuilds.spectre.bluetooth

import android.content.Context
import dev.thomasbuilds.spectre.bluetooth.gatt.namesByCode

private const val ASSET = "cid.txt"

class CompanyIdLookup(
  context: Context
) {
  private val table by lazy { context.namesByCode(ASSET) }

  fun name(id: Int): String? = table[id]
}
