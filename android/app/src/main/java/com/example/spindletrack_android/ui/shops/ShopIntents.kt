package com.example.spindletrack_android.ui.shops

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.spindletrack_android.data.shops.ShopDirections
import com.example.spindletrack_android.data.shops.ShopDirectionsPlan

/** Opens the best available directions target, then the browser, then gives up quietly. */
fun openShopDirections(context: Context, plan: ShopDirectionsPlan) {
    val schemes = listOfNotNull(plan.navigationUri, plan.geoUri)
    for (uri in schemes) {
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
        }.isSuccess
        if (opened) return
    }
    if (plan.browserUrl.isNotEmpty()) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(plan.browserUrl)))
        }
    }
}

fun openShopDialer(context: Context, contactNumber: String?) {
    val uri = ShopDirections.telUri(contactNumber) ?: return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(uri)))
    }
}
