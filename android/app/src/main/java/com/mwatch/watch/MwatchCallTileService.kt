package com.mwatch.watch

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Tuile Wear OS placée juste à droite du cadran à aiguilles :
 * - Gros bouton rouge URGENCE (Joseph 06 63 14 42 69)
 * - Bouton bleu BUREAU (06 99 94 51 52)
 * - Menu géolocalisation (📍 ENVOYER POSITION) qui envoie directement le point GPS
 */
class MwatchCallTileService : TileService() {

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> {
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(buildRootLayout(this))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()
        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> {
        return Futures.immediateFuture(
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES_VERSION)
                .build()
        )
    }

    private fun launchButton(
        context: Context,
        id: String,
        title: String,
        subtitle: String,
        bgColor: Int,
        heightDp: Float,
        callNumber: String? = null,
        sendLocation: Boolean = false
    ): LayoutElementBuilders.LayoutElement {
        val activityBuilder = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(context.packageName)
            .setClassName(MainActivity::class.java.name)
        if (callNumber != null) {
            activityBuilder.addKeyToExtraMapping(
                MainActivity.EXTRA_CALL_NUMBER,
                ActionBuilders.stringExtra(callNumber)
            )
        }
        if (sendLocation) {
            activityBuilder.addKeyToExtraMapping(
                MainActivity.EXTRA_SEND_LOCATION,
                ActionBuilders.booleanExtra(true)
            )
        }
        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId(id)
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(activityBuilder.build())
                    .build()
            )
            .build()

        val col = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(title)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(if (callNumber != null) 14f else 11f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(0xFFFFFFFF.toInt()))
                            .build()
                    )
                    .build()
            )
        if (subtitle.isNotEmpty()) {
            col.addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(subtitle)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(10f))
                            .setColor(argb(0xFFF1F5F9.toInt()))
                            .build()
                    )
                    .build()
            )
        }

        return LayoutElementBuilders.Box.Builder()
            .setWidth(dp(162f))
            .setHeight(dp(heightDp))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(clickable)
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(bgColor))
                            .setCorner(
                                ModifiersBuilders.Corner.Builder()
                                    .setRadius(dp(heightDp / 2f))
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .addContent(col.build())
            .build()
    }

    private fun buildRootLayout(context: Context): LayoutElementBuilders.LayoutElement {
        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF000000.toInt()))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        launchButton(
                            context,
                            "call_joseph",
                            "🚨 URGENCE JOSEPH",
                            "06 63 14 42 69",
                            0xFFDC2626.toInt(),
                            52f,
                            callNumber = BuildConfig.GUARDIAN_NUMBER
                        )
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(7f)).build())
                    .addContent(
                        launchButton(
                            context,
                            "call_bureau",
                            "📞 BUREAU",
                            "06 99 94 51 52",
                            0xFF2563EB.toInt(),
                            42f,
                            callNumber = BuildConfig.OFFICE_NUMBER
                        )
                    )
                    .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(7f)).build())
                    .addContent(
                        launchButton(
                            context,
                            "send_gps",
                            "📍 ENVOYER POSITION",
                            "",
                            0xFF0F766E.toInt(),
                            34f,
                            sendLocation = true
                        )
                    )
                    .build()
            )
            .build()
    }

    companion object {
        private const val RESOURCES_VERSION = "3"
    }
}
