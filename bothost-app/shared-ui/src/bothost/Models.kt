package bothost

data class StepUi(val key: String, val label: String, val state: String, val detail: String)
data class BotUi(
    val id: String, val name: String, val state: String, val steps: List<StepUi>, val pid: Int?, val uptime: Long, val mem: Long,
    val restarts: Int, val error: String, val hint: String, val canFix: Boolean, val libDone: Int, val libTotal: Int, val username: String?,
)
data class EventUi(val ts: Long, val kind: String, val detail: String, val seconds: Double?)
data class ServerUi(
    val uptime: Long, val outages: Int, val autoRestarts: Int, val longestOutage: Int, val availability: Double, val strip: List<Int>,
    val lastEvent: EventUi?, val cpu: Double, val ram: Double, val disk: Double, val ramUsed: Long, val ramTotal: Long,
    val diskUsed: Long, val diskTotal: Long, val version: String,
)
data class OverviewUi(val server: ServerUi, val bots: List<BotUi>)
data class LogLineUi(val t: String, val k: String, val x: String)
data class FileUi(val name: String, val dir: Boolean, val size: Long, val mtime: Long, val children: Int, val secret: Boolean, val main: Boolean)
data class UpdateUi(val current: String, val latest: String?, val available: Boolean, val configured: Boolean, val notes: String)

fun fmtDuration(s: Long): String {
    val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
    return if (d > 0) "${d}d ${"%02d".format(h)}h ${"%02d".format(m)}m" else if (h > 0) "${h}h ${"%02d".format(m)}m" else "${m}m ${"%02d".format(s % 60)}s"
}
fun fmtSize(b: Long): String = when {
    b < 1024 -> "$b B"; b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0); b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / 1048576.0); else -> "%.1f GB".format(b / 1073741824.0)
}
fun fmtAgo(ts: Long, now: Long = System.currentTimeMillis() / 1000): String {
    val d = now - ts
    return when { d < 60 -> "الآن"; d < 3600 -> "قبل ${d / 60} د"; d < 86400 -> "قبل ${d / 3600} س"; else -> "قبل ${d / 86400} يوم" }
}
