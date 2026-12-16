import bothost.*
fun main(a: Array<String>) {
    val api = Api(a[0]); api.login("tester", "testpass1")
    val bad = try { Api(a[0]).login("tester", "x"); false } catch (e: ApiError) { e.code == 401 }
    check(bad) { "wrong password must be 401" }
    val b = api.createBot("kt-bot"); println("bot ${b.id}")
    api.upload(b.id, "", "main.py", "print('hi')\nimport time\ntime.sleep(60)\n".toByteArray(), false)
    println("files " + api.files(b.id, "").map { it.name })
    api.writeFile(b.id, "main.py", "print('v2')\n", false)
    check(api.readFile(b.id, "main.py").contains("v2"))
    api.mkdir(b.id, "sub"); check(api.files(b.id, "").any { it.name == "sub" && it.dir })
    api.action(b.id, "start"); Thread.sleep(3000)
    val (ls, nx, snap) = api.logs(b.id, "kt-bot", 0); println("state ${snap.state} lines ${ls.size} next $nx err='${snap.error}'")
    val ov = api.overview(); println("overview bots=${ov.bots.size} avail=${ov.server.availability} v=${ov.server.version}")
    println("update " + api.updateCheck())
    api.action(b.id, "stop"); api.deleteBot(b.id); println("KT API OK")
}
