package dev.thomasbuilds.spectre.wifi

import android.net.wifi.ScanResult
import android.os.Build
import java.nio.ByteOrder
import java.util.EnumSet

private const val RSN_ELEMENT = 48
private const val RSN_CIPHER_LIST_OFFSET = 6
private const val RSN_MFP_REQUIRED = 1 shl 6
private const val RSN_MFP_CAPABLE = 1 shl 7
private val CIPHERS = listOf("GCMP-256", "GCMP-128", "CCMP-256", "CCMP", "TKIP", "SMS4", "WEP")

// A group reads like RSN-PSK+SAE-CCMP-128+GCMP-256. A hyphen before a number is part of the cipher's name.
private val PART_SEPARATOR = Regex("-(?!\\d)")

internal class WifiCapabilities(
  val security: Set<WifiSecurity>,
  val ciphers: List<String>,
  val hasWps: Boolean,
  val managementFrameProtection: ManagementFrameProtection
)

internal fun ScanResult.parseCapabilities(): WifiCapabilities {
  val capabilities = capabilities.orEmpty()
  // Android 16 renamed CCMP to CCMP-128. RSNO is only a flag: the override it stands for has its own RSN group.
  val groups = capabilities.replace("CCMP-128", "CCMP").split('[', ']').filter { it.isNotEmpty() && it != "RSNO" }
  val groupCiphers = groups.flatMap { it.split(PART_SEPARATOR).last().split('+') }
  // Android 12 and 13 leave MFPR and MFPC out for most access points.
  val rsnFlags = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && "[RSN" in capabilities) rsnFlags() else 0
  val mfpRequired = "MFPR" in capabilities || rsnFlags and RSN_MFP_REQUIRED != 0
  val mfpCapable = "MFPC" in capabilities || rsnFlags and RSN_MFP_CAPABLE != 0
  val security = EnumSet.noneOf(WifiSecurity::class.java)
  for (group in groups) {
    when {
      group.startsWith("WPA-") -> {
        security += WifiSecurity.WPA
        if ("PSK" in group) security += WifiSecurity.PSK
        if ("EAP" in group) security += WifiSecurity.EAP
      }

      group.startsWith("RSN") || group.startsWith("WPA2") || group.startsWith("WPA3") -> {
        security += rsnSecurity(group, mfpRequired, mfpCapable)
      }

      group.startsWith("WAPI") -> {
        security += WifiSecurity.WAPI
      }

      group.startsWith("WEP") -> {
        security += WifiSecurity.WEP
      }
    }
  }
  if ("ESS" in groups && (security.isEmpty() || "OWE_TRANSITION" in capabilities)) security += WifiSecurity.OPEN
  return WifiCapabilities(
    security = security,
    ciphers = CIPHERS.filter { it in groupCiphers } + listOfNotNull("Unknown".takeIf { "?" in groupCiphers || "None" in groupCiphers }),
    hasWps = "WPS]" in capabilities,
    managementFrameProtection =
      when {
        mfpRequired -> ManagementFrameProtection.REQUIRED
        mfpCapable -> ManagementFrameProtection.CAPABLE
        else -> ManagementFrameProtection.NONE
      }
  )
}

private fun rsnSecurity(
  group: String,
  mfpRequired: Boolean,
  mfpCapable: Boolean
): Set<WifiSecurity> =
  buildSet {
    val suiteB = "SUITE_B_192" in group
    val sha1 = "EAP/SHA1" in group
    val wpa3EnterpriseOnly = "EAP/SHA256" in group && !sha1 && mfpRequired
    val wpa3EnterpriseTransition = "EAP/SHA256" in group && sha1 && !mfpRequired && mfpCapable
    if ("SAE" in group || suiteB || group.startsWith("WPA3") || wpa3EnterpriseOnly || wpa3EnterpriseTransition) add(WifiSecurity.WPA3)
    if ("OWE" in group) add(WifiSecurity.OWE)
    if ("PSK" in group) addAll(listOf(WifiSecurity.WPA2, WifiSecurity.PSK))
    if ("EAP" in group) {
      add(WifiSecurity.EAP)
      if (!suiteB && !wpa3EnterpriseOnly) add(WifiSecurity.WPA2)
    }
    if (isEmpty()) add(WifiSecurity.WPA2)
  }

/** The flags behind the lists of ciphers and key types in the RSN element, 0 if they are missing. */
private fun ScanResult.rsnFlags(): Int =
  try {
    val rsn = informationElements.first { it.id == RSN_ELEMENT }.bytes.order(ByteOrder.LITTLE_ENDIAN)
    val keyTypes = RSN_CIPHER_LIST_OFFSET + 2 + 4 * rsn.getShort(RSN_CIPHER_LIST_OFFSET)
    rsn.getShort(keyTypes + 2 + 4 * rsn.getShort(keyTypes)).toInt()
  } catch (_: RuntimeException) {
    // The element is missing or cut off. Without any elements, Android's getter itself fails.
    0
  }
