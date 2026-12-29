package dev.vitreo.launcher.island

import android.app.Notification
import dev.vitreo.launcher.core.IslandEvents
import dev.vitreo.launcher.data.Notice

/** Consume the whole batch for deduplication but only animate the newest eligible alert. */
internal fun IslandEvents.latestAlert(
    notices: List<Notice>, fresh: Set<String>, ownPackage: String, now: Long,
): Notice? {
    var latest: Notice? = null
    for (notice in notices) {
        if (notice.key !in fresh || notice.packageName == ownPackage || notice.ongoing || notice.mediaNotice ||
            notice.visibility == Notification.VISIBILITY_SECRET || notice.channelVisibility == Notification.VISIBILITY_SECRET) continue
        if (!accept(notice.key, notice.title + "\u0000" + notice.text, notice.time, now)) continue
        if (latest == null || notice.time > latest.time) latest = notice
    }
    return latest
}
