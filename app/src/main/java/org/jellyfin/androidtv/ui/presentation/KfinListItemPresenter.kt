package org.jellyfin.androidtv.ui.presentation

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.leanback.widget.Presenter
import org.jellyfin.androidtv.ui.AsyncImageView
import org.jellyfin.androidtv.ui.itemhandling.BaseItemPersonBaseRowItem
import org.jellyfin.androidtv.ui.itemhandling.BaseRowItem
import org.jellyfin.androidtv.util.apiclient.getUrl
import org.jellyfin.androidtv.util.apiclient.primaryImage
import org.jellyfin.sdk.api.client.ApiClient
import org.koin.java.KoinJavaComponent

// KFIN: vertical list rows - thumbnail left, title + description right.
// Episodes: name + overview; seasons: name + overview; people: role + real name
class KfinListItemPresenter @JvmOverloads constructor(
	// KFIN: extra gap above the pill, dp (first row under the buttons)
	private val extraTopPaddingDp: Int = 0,
) : Presenter() {
	class ViewHolder(pillView: View, root: View) : Presenter.ViewHolder(root) {
		val pill: LinearLayout = pillView as LinearLayout
		val titleRow: LinearLayout = (pill.getChildAt(0) as LinearLayout).getChildAt(0) as LinearLayout
		val title: TextView = titleRow.getChildAt(0) as TextView
		val badge: TextView = titleRow.getChildAt(1) as TextView
		val description: TextView = (pill.getChildAt(0) as LinearLayout).getChildAt(1) as TextView
		val image: AsyncImageView = pill.getChildAt(1) as AsyncImageView
	}

	override fun onCreateViewHolder(parent: ViewGroup): ViewHolder {
		val context = parent.context
		val density = context.resources.displayMetrics.density
		fun dp(value: Int) = (value * density).toInt()

		val image = AsyncImageView(context)
		val title = TextView(context).apply {
			textSize = 16f
			setTypeface(typeface, android.graphics.Typeface.BOLD)
			setTextColor(0xFFFFFFFF.toInt())
			maxLines = 1
		}
		val description = TextView(context).apply {
			textSize = 13f
			setTextColor(0xB3FFFFFF.toInt())
			// KFIN: the pill is fixed to the description block's width - the text
			// can never stretch it, overflow ends with "..."
			maxLines = 2
			ellipsize = android.text.TextUtils.TruncateAt.END
			val screenW = context.resources.displayMetrics.widthPixels
			maxWidth = screenW - ((253 + 16 + 160 + 12) * context.resources.displayMetrics.density).toInt()
		}
		// KFIN: season badge - unplayed episode count or a watched check
		val badge = TextView(context).apply {
			textSize = 13f
			setTypeface(typeface, android.graphics.Typeface.BOLD)
			setTextColor(0xFFFFFFFF.toInt())
			background = android.graphics.drawable.GradientDrawable().apply {
				cornerRadius = 10 * density
				setColor(0xE6000000.toInt())
				setStroke((1 * density).toInt(), 0x24FFFFFF)
			}
			setPadding(dp(8), dp(2), dp(8), dp(2))
			visibility = View.GONE
		}
		val titleRow = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			addView(title)
			addView(badge, LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.WRAP_CONTENT,
				LinearLayout.LayoutParams.WRAP_CONTENT
			).apply { leftMargin = dp(8) })
		}
		val texts = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(12), 0, 0, 0)
			addView(titleRow)
			addView(description)
		}
		// KFIN: rounded poster corners
		image.clipToOutline = true
		image.outlineProvider = object : android.view.ViewOutlineProvider() {
			override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
				outline.setRoundRect(0, 0, view.width, view.height, 16 * density)
			}
		}
image.post { image.invalidateOutline() }
		val pill = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(dp(8), dp(6), dp(8), dp(6))
			// KFIN: leanback ignores layoutParams - force the full row width
			minimumWidth = parent.width
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
			)
			// KFIN: title + description on the left, poster at the right edge
			addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
			addView(image, LinearLayout.LayoutParams(dp(160), dp(90)))
		}
		// KFIN: the extra gap lives OUTSIDE the pill - the pill's background
		// spans its own padding, so padding there would fatten the pill
		// instead of widening the gap
		val root = if (extraTopPaddingDp > 0) LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			isFocusable = true
			setPadding(0, dp(extraTopPaddingDp), 0, 0)
			addView(pill)
		} else pill.apply { isFocusable = true }
		return ViewHolder(pill, root)
	}

	override fun onBindViewHolder(holder: Presenter.ViewHolder, item: Any?) {
		val vh = holder as ViewHolder
		val rowItem = item as BaseRowItem
		val api = KoinJavaComponent.get<ApiClient>(ApiClient::class.java)
		val density = vh.view.resources.displayMetrics.density

		when (item) {
			is BaseItemPersonBaseRowItem -> {
				vh.badge.visibility = View.GONE
				vh.title.text = item.person.role ?: item.person.name
				vh.description.text = item.person.name
				// KFIN: fixed photo slot, the image is cropped to fill it
				vh.image.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
				vh.image.load(item.person.primaryImage?.getUrl(api, maxWidth = 160), null, null, 0.67, 0)
				vh.image.layoutParams.width = (60 * density).toInt()
			}
			else -> {
				vh.title.text = rowItem.getName(vh.view.context)
				val overview = rowItem.getSummary(vh.view.context).orEmpty()
				vh.description.text = if (overview.isNotEmpty()) overview
					else rowItem.baseItem?.childCount?.let { "$it серий" }.orEmpty()
				// KFIN: seasons show a portrait poster (60x90), episodes a
				// landscape still (160x90) - both fill the slot (CENTER_CROP) so
				// the view's rounded outline actually clips the image corners
				val itemType = rowItem.baseItem?.type
				val isSeason = itemType == org.jellyfin.sdk.model.api.BaseItemKind.SEASON
				val isEpisode = itemType == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE
				// KFIN: season badge - unplayed count / watched check;
				// episode badge - watched check only
				val ud = rowItem.baseItem?.userData
				when {
					isSeason && ud?.played == true -> {
						vh.badge.text = "✓"
						vh.badge.visibility = View.VISIBLE
					}
					isSeason && (ud?.unplayedItemCount ?: 0) > 0 -> {
						vh.badge.text = (ud?.unplayedItemCount ?: 0).toString()
						vh.badge.visibility = View.VISIBLE
					}
					isEpisode && ud?.played == true -> {
						vh.badge.text = "✓"
						vh.badge.visibility = View.VISIBLE
					}
					else -> vh.badge.visibility = View.GONE
				}
				// KFIN: episode stills sit on the LEFT of the pill,
				// season posters stay on the right
				vh.pill.removeView(vh.image)
				if (isEpisode) vh.pill.addView(vh.image, 0) else vh.pill.addView(vh.image)
				vh.image.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
				vh.image.load(rowItem.getImage(org.jellyfin.androidtv.constant.ImageType.POSTER)?.getUrl(api, maxWidth = 320), null, null, if (isSeason) 0.67 else 1.78, 0)
				vh.image.layoutParams.width = ((if (isSeason) 60 else 160) * density).toInt()
			}
		}
		vh.image.layoutParams.height = (90 * density).toInt()
		vh.image.requestLayout()
		vh.image.invalidateOutline()
		// KFIN: leanback overwrites the row's params - force the width of the
		// description block (screen minus the 28dp left + 225dp right guides),
		// which also ends exactly at the actors grid's right edge
		val widthPx = vh.view.resources.displayMetrics.widthPixels
		// KFIN: the width constraint belongs on the pill itself - the wrapper
		// only wraps it, otherwise the pill keeps the stale creation-time width
		vh.pill.minimumWidth = widthPx - (253 * density).toInt()
		vh.view.minimumWidth = vh.pill.minimumWidth
		vh.view.requestLayout()

		// KFIN: gray pill with the soft menu outline; white fill + dark text on focus
		val bg = android.graphics.drawable.GradientDrawable().apply {
			cornerRadius = 12 * density
			setColor(0xFF000000.toInt())
			setStroke((1 * density).toInt(), 0x24FFFFFF)
		}
		vh.pill.background = bg
		vh.view.setOnFocusChangeListener { _, focused ->
			bg.setColor(if (focused) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
			val content = if (focused) 0xE6000000.toInt() else 0xFFFFFFFF.toInt()
			vh.title.setTextColor(content)
			vh.description.setTextColor(if (focused) 0xE6000000.toInt() else 0xB3FFFFFF.toInt())
		}
	}

	override fun onUnbindViewHolder(holder: Presenter.ViewHolder) = Unit
}
