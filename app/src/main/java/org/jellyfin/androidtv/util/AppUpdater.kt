package org.jellyfin.androidtv.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.jellyfin.androidtv.BuildConfig
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object AppUpdater {
	private const val releasesUrl = "https://api.github.com/repos/kad-lex/kfin-androidtv/releases?per_page=10"

	data class Release(
		val version: String,
		val downloadUrl: String,
	)

	fun findLatestRelease(): Release {
		val releases = JSONArray(request(releasesUrl) { connection ->
			connection.inputStream.bufferedReader().use { it.readText() }
		})
		for (index in 0 until releases.length()) {
			val release = releases.getJSONObject(index)
			val assets = release.getJSONArray("assets")
			for (assetIndex in 0 until assets.length()) {
				val asset = assets.getJSONObject(assetIndex)
				if (asset.getString("name").endsWith(".apk")) {
					return Release(
						version = release.getString("tag_name").removePrefix("v"),
						downloadUrl = asset.getString("browser_download_url"),
					)
				}
			}
		}
		throw IOException("No APK found in GitHub releases")
	}

	fun isCurrentVersion(release: Release) = release.version == BuildConfig.VERSION_NAME

	fun download(context: Context, release: Release, onProgress: (Int?) -> Unit): File {
		val directory = File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }
		val target = File(directory, "kfin-${release.version}.apk")
		val partial = File(directory, "${target.name}.part")
		partial.delete()
		try {
			request(release.downloadUrl) { connection ->
				val total = connection.contentLengthLong
				connection.inputStream.use { input ->
					partial.outputStream().buffered().use { output ->
						val buffer = ByteArray(64 * 1024)
						var downloaded = 0L
						var lastProgress: Int? = -1
						while (true) {
							val count = input.read(buffer)
							if (count < 0) break
							output.write(buffer, 0, count)
							downloaded += count
							val progress = if (total > 0) (downloaded * 100 / total).toInt() else null
							if (progress != lastProgress) {
								onProgress(progress)
								lastProgress = progress
							}
						}
					}
				}
			}
			if (partial.length() == 0L) throw IOException("Downloaded APK is empty")
			target.delete()
			if (!partial.renameTo(target)) throw IOException("Unable to save downloaded APK")
			return target
		} catch (error: Throwable) {
			partial.delete()
			throw error
		}
	}

	fun install(context: Context, apk: File): Boolean {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
			context.startActivity(Intent(
				Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
				Uri.parse("package:${context.packageName}"),
			).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
			return false
		}
		val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
		context.startActivity(Intent(Intent.ACTION_VIEW).apply {
			setDataAndType(uri, "application/vnd.android.package-archive")
			addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
		})
		return true
	}

	private fun <T> request(url: String, block: (HttpURLConnection) -> T): T {
		val connection = URL(url).openConnection() as HttpURLConnection
		try {
			connection.connectTimeout = 15_000
			connection.readTimeout = 30_000
			connection.instanceFollowRedirects = true
			connection.setRequestProperty("Accept", "application/vnd.github+json")
			connection.setRequestProperty("User-Agent", "KFIN-AndroidTV")
			if (connection.responseCode !in 200..299) throw IOException("GitHub returned HTTP ${connection.responseCode}")
			return block(connection)
		} finally {
			connection.disconnect()
		}
	}
}
