package org.alerteqaa.nashie

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What needs no screen to be checked. */
class LogicTest {
    private fun json(text: String): JsonObject = JsonParser.parseString(text).asJsonObject
    private fun rating(selected: Int) = (1..5).map { json("""{"label":"$it","selected":${it == selected},"action":{"type":"command","name":"rate","args":["s","2026-11-09","conduct",$it,"by"]}}""") }
    private fun valueOf(segment: JsonObject) = segment.o("action")!!.getAsJsonArray("args")[3].asInt

    @Test fun ratingSendsWhatTheServerKeeps() {
        val fair = fairRating(rating(0))
        assertEquals(listOf("ممتاز", "حسن", "يحتاج عناية"), fair.map { it.s("label") })
        assertEquals(listOf(0, 1, 2), fair.map(::valueOf))
        assertEquals("ممتاز", fair.single { it.b("selected") }.s("label"))
        assertEquals("يحتاج عناية", fairRating(rating(2)).single { it.b("selected") }.s("label"))
    }
    @Test fun otherSegmentsAreLeftAlone() {
        val attendance = listOf(json("""{"label":"حاضر","action":{"type":"command","name":"setAttendance","args":[]}}"""))
        assertEquals(attendance, fairRating(attendance))
    }
    @Test fun aTitleAloneIsNotAName() {
        assertEquals("أ. خالد", calledBy("أ.", "أ. خالد الزعبي"))
        assertEquals("الشيخ ماجد", calledBy("الشيخ", "الشيخ ماجد الشيّاب"))
        assertEquals("يوسف", calledBy("يوسف", "يوسف"))
        assertNull(calledBy(null, "طارق"))
    }
    @Test fun theChosenChildFollowsToTheOtherTabs() {
        val nav = Nav("home")
        nav.tab = "file"; nav.push(Route("day")); nav.tab = "home"
        nav.replaceParam("student", "NSH-2")
        nav.select("file")
        assertEquals(listOf(Route("file", params = mapOf("student" to "NSH-2"))), nav.stack)
        nav.select("alerts")
        assertEquals(Route("alerts"), nav.stack.single())
    }
    @Test fun aFilterOfOneTabStaysThere() {
        val nav = Nav("applications")
        nav.replaceParam("stage", "interview"); nav.select("halaqas")
        assertEquals(Route("halaqas"), nav.stack.single())
    }
    @Test fun theGardenSaysWhereEachJuzStands() {
        assertEquals("زيتون", speciesName(30)); assertEquals("عنب", speciesName(26)); assertEquals("زيتون", speciesName(25))
        assertEquals("حفظتَه، وهذه ثمرته", juzStanding(30, 1, 0.4, false))
        assertEquals("ينمو الآن، ٤٠٪ منه محفوظ", juzStanding(29, 1, 0.4, false))
        assertEquals("بذرةٌ تنتظر حفظكِ", juzStanding(28, 1, 0.4, true)); assertEquals("ينمو الآن، ٥٧٪ منه محفوظ", juzStanding(29, 1, 0.57, false))
        val scene = gardenScene(json("""{"juz":33,"part":1.4,"decor":["arch"]}"""), dark = false, still = true)
        assertEquals(30, scene.i("held")); assertEquals(1.0, scene.d("part")!!, 0.0); assertEquals(listOf("arch"), scene.strings("decor"))
    }
    @Test fun theIndexOpensEachSurahOnItsPage() {
        assertEquals(114, SURAH_PAGES.size); assertEquals(30, JUZ_PAGES.size)
        assertEquals("الكهف", SURAHS[surahAt(293)]); assertEquals("الناس", SURAHS[surahAt(604)]); assertEquals("الفاتحة", SURAHS[surahAt(1)])
    }
    @Test fun aSpanIsNamedAndPlacedAsTheServerDoes() {
        assertEquals(604, PAGE_START.size); assertEquals(567, pageOf(69013)); assertEquals(1, pageOf(1001)); assertEquals(604, pageOf(114006))
        assertEquals("الحاقة ١٣–٣٠", spanName(69, 13, 30)); assertEquals("سورة الناس", spanName(114, 1, 6)); assertEquals("الملك ٥", spanName(67, 5, 5))
        assertNull(ayahsIn(114, 1, 7)); assertNull(ayahsIn(2, 9, 3)); assertNull(ayahsIn(2, null, 3)); assertEquals(1..5, ayahsIn(2, 1, 5))
        val dollar = "$"
        val filled = substitute(json("""{"a":["s","2026-11-10",["${dollar}portion"]]}"""), mapOf("portion" to json("""{"type":"hifz"}""")))
        assertEquals("""{"a":["s","2026-11-10",[{"type":"hifz"}]]}""", filled.toString())
    }
    @Test fun aFormSaysWhatItLacksAndSendsWhatTheServerTakes() {
        val fields = listOf("""{"key":"name","label":"الاسم","kind":"text","required":true,"step":"الطالب"}""", """{"key":"juz","label":"الأجزاء","kind":"number","required":true,"max":30,"step":"الطالب"}""", """{"key":"ill","label":"حالة صحية؟","kind":"toggle","step":"الصحة"}""",
            """{"key":"what","label":"صف الحالة","kind":"multiline","required":true,"step":"الصحة","when":{"key":"ill","value":true}}""", """{"key":"phone","label":"الهاتف","kind":"phone","required":true,"step":"الأسرة"}""", """{"key":"agree","label":"نلتزم","kind":"toggle","required":true,"step":"الأسرة"}""", """{"key":"reciter","label":"القارئ","kind":"choice","number":true,"step":"الأسرة"}""").map(::json)
        assertEquals(listOf("الطالب", "الصحة", "الأسرة"), formParts(fields).map { it.first })
        assertEquals("الاسم", lacking(fields, mapOf("name" to " ")))
        assertEquals("الأجزاء", lacking(fields, mapOf("name" to "سالم", "juz" to "٣١")))
        val answers = mapOf<String, Any?>("name" to " سالم ", "juz" to "٣", "ill" to false, "what" to "قديم", "phone" to "٠٧٠٠٠٠٠٠١٠", "agree" to false, "reciter" to "12")
        assertEquals("الهاتف", lacking(fields, answers))
        assertEquals("نلتزم", lacking(fields, answers + ("phone" to "٠٧٩" + "٠٠٠٠٠٠١")))
        assertNull(lacking(fields, answers + ("phone" to "٠٧٩" + "٠٠٠٠٠٠١") + ("agree" to true)))
        assertEquals("صف الحالة", lacking(fields, mapOf("name" to "سالم", "juz" to "3", "ill" to true, "what" to "")))
        val sent = formValues(fields, answers)
        assertEquals("سالم", sent["name"]); assertEquals(3, sent["juz"]); assertEquals("", sent["what"]); assertEquals("0700000010", sent["phone"]); assertEquals(12, sent["reciter"])
    }
    @Test fun theCircleReadsTheSitting() {
        fun row(name: String, chosen: String?, mark: String?) = json("""{"id":"$name","title":"$name","avatar":{"letter":"س","girl":false}${if (mark != null) ",\"trailing\":\"$mark\"" else ""},"segments":[${listOf("حاضر", "متأخّر", "غائب").joinToString(",") { """{"label":"$it","selected":${it == chosen},"action":{"name":"setAttendance","args":[]}}""" }}]}""")
        val rows = listOf(row("سالم", "حاضر", "٩٤"), row("نبيل", "متأخّر", null), row("رامي", "غائب", null), row("أنس", null, null))
        assertEquals(listOf(Place.HEARD, Place.LATE, Place.ABSENT, Place.WAITING), seatsOf(rows)!!.map { it.place })
        assertNull(seatsOf(rows.take(1)))
        assertNull(seatsOf(listOf(json("""{"id":"a","title":"a"}"""), json("""{"id":"b","title":"b"}"""))))
        val angles = seatAngles(9); assertEquals(38.0, angles.first(), 0.01); assertEquals(322.0, angles.last(), 0.01); assertEquals(180.0, angles[4], 0.01)
        val stats = json("""{"type":"stats","items":[]}"""); val list = json("""{"type":"rows"}""").apply { add("rows", com.google.gson.JsonArray().apply { rows.forEach { add(it) } }) }
        assertEquals(listOf("circle", "rows"), withCircle("today", listOf(stats, list)).map { it.s("type") })
        assertEquals("حضر ٢ من ٤، وسُمّع ١", withCircle("today", listOf(stats, list))[0].s("line"))
        assertEquals(listOf("stats", "rows"), withCircle("students", listOf(stats, list)).map { it.s("type") })
    }

    /* ——— 1.4.0: what the phone does by itself ——— */
    private fun text(role: String, file: String): String = javaClass.classLoader!!.getResource("screens/$role/$file")!!.readText()
    private fun saved(role: String, key: String): JsonObject = json(text(role, json(text(role, "index.json")).get(key).asString))
    private fun blocks(role: String, key: String) = saved(role, key).o("screen")!!.a("blocks")
    private val book by lazy { Finder.read(java.io.File("src/main/assets/words.txt").readLines()) }
    private fun find(text: String) = Finder.search(book, text)

    @Test fun everyAyahHasItsLineAndItsPage() {
        assertEquals(6236, book.size); assertEquals(6236, codesOf(1001, 114006).size)
        assertEquals(codesOf(1001, 114006), (1..604).flatMap { codesOn(it) })
        assertEquals(codesOf(18054, 18061), listOf(18054, 18055, 18056, 18057, 18058, 18059, 18060, 18061))
        assertEquals(listOf(71028, 72001, 72002), codesOf(71028, 72002))
        assertEquals("نوح ٢٨ – الجن ٢", passageName(71028, 72002)); assertEquals("الكهف ٥٤–٦١", passageName(18054, 18061)); assertEquals("سورة الفاتحة", passageName(1001, 1007)); assertEquals("الفيل – قريش", passageName(105001, 106004))
        assertEquals("الكهف", SURAHS[surahOf(300)])
    }
    @Test fun aWordOfAnAyahIsFound() {
        assertEquals(31, find("فبأي آلاء ربكما تكذبان").size)
        find("إبراهيم").let { found -> assertEquals(69, found.size); assertEquals(58, found.count { it.exact }) }
        assertEquals(2255, find("الله لا إله إلا هو الحي القيوم لا تأخذه").single().code)
        find("ألم يروا إلى الطير").single().let { assertEquals(16079, it.code); assertEquals(1..4, it.from..it.to); assertEquals(275, pageOf(it.code)) }
        // Written as people write, not as the mushaf prints.
        assertEquals(89, find("يا أيها الذين آمنوا").size); assertTrue(find("الليل").size > 60); assertTrue(find("والليل إذا يغشى").any { it.code == 92001 }); assertTrue(find("شيئا").size > 60)
        for (word in listOf("يا موسى", "الرؤيا", "هنيئا مريئا", "داوود", "ها أنتم", "يسأل", "الصلاة", "السماوات", "الرحمن", "يسألونك", "العالمين", "التوراة")) assertTrue(word, find(word).isNotEmpty())
        assertTrue(find("ا").isEmpty()); assertTrue(find("   ").isEmpty()); assertTrue(find("ظظظظ").isEmpty())
        assertEquals("في آيةٍ واحدة", ayahsSaid(1, false)); assertEquals("في آيتين", ayahsSaid(2, false)); assertEquals("في ٣ آيات", ayahsSaid(3, false)); assertEquals("في ١٢ آيةً", ayahsSaid(12, false)); assertEquals("في ٣٠٠ آيةً أو أكثر", ayahsSaid(300, true))
    }
    @Test fun aPlaceMayBeWrittenInstead() {
        for (text in listOf("البقرة ٢٥٥", "البقرة آية ٢٥٥", "البقرة، الآية ٢٥٥", "2:255", "٢:٢٥٥")) assertEquals(text, 2255, Finder.place(text)[0].verse)
        assertEquals(293, Finder.place("الكهف")[0].page); assertEquals(300, Finder.place("صفحة ٣٠٠")[0].page); assertEquals(518, Finder.place("سورة ق")[0].page)
        assertEquals("الكهف، الآية ١٠", Finder.place("الكهف ١٠")[0].label); assertEquals(82, Finder.place("جزء ٥")[0].page)
        assertEquals(listOf("صفحة ٥", "الجزء ٥"), Finder.place("٥").map { it.label })
        assertTrue(Finder.place("99999999999999").isEmpty()); assertTrue(Finder.place("الكهف ٩٠٠").isEmpty()); assertTrue(Finder.place("صفحة ٦٠٥").isEmpty())
    }
    @Test fun aPageIsMarkedAndLifted() {
        val one = Marks.turned(emptyList(), 300, 1L); assertEquals(listOf(300), one.map { it.page })
        val two = Marks.turned(one, 5, 2L); assertEquals(listOf(5, 300), two.map { it.page }); assertEquals(listOf(300), Marks.turned(two, 5, 3L).map { it.page })
        assertEquals(60, (1..70).fold(emptyList<Mark>()) { marks, page -> Marks.turned(marks, page, page.toLong()) }.size)
        val back = Marks.read(Marks.written(two)); assertEquals(listOf(5, 300), back.map { it.page }); assertEquals(2L, back[0].at)
        assertTrue(Marks.read("not json").isEmpty()); assertTrue(Marks.read(null).isEmpty())
    }
    @Test fun theReminderRingsAtItsNextTimeAndOnce() {
        val zone = java.time.ZoneId.of("Asia/Amman"); fun at(day: Int, hour: Int, minute: Int = 0) = java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone)
        // 27 December 2026 is a Sunday.
        assertEquals(at(27, 17), Remind.next(at(27, 9), (1..7).toSet(), 17 * 60)); assertEquals(at(28, 17), Remind.next(at(27, 17), (1..7).toSet(), 17 * 60))
        assertEquals(at(30, 17, 30), Remind.next(at(27, 9), setOf(3), 17 * 60 + 30)); assertNull(Remind.next(at(27, 9), emptySet(), 17 * 60))
        // The same day again, a week away.
        assertEquals(java.time.ZonedDateTime.of(2027, 1, 3, 17, 0, 0, 0, zone), Remind.next(at(27, 18), setOf(7), 17 * 60))
        val plan = Reminder(true, (1..7).toSet(), 17 * 60); val five = at(27, 17).toInstant().toEpochMilli()
        assertEquals(five, Remind.due(at(27, 17, 1), plan, 0L)); assertEquals(five, Remind.due(at(27, 18), plan, five - 1))
        assertNull("it rang twice", Remind.due(at(27, 17, 2), plan, five)); assertNull("it rang hours late", Remind.due(at(27, 21), plan, 0L)); assertNull(Remind.due(at(27, 17, 1), Reminder(false, plan.days, plan.minute), 0L))
        assertEquals("٥:٠٠ م", hourSaid(17 * 60)); assertEquals("١٢:٠٥ م", hourSaid(12 * 60 + 5)); assertEquals("١٢:٣٠ ص", hourSaid(30)); assertEquals("٧:٠٠ ص", hourSaid(7 * 60))
        assertEquals("يرنّ اليوم", ringsSaid(at(27, 9), at(27, 17))); assertEquals("يرنّ غداً", ringsSaid(at(27, 18), at(28, 17))); assertEquals("يرنّ يوم الأربعاء", ringsSaid(at(27, 18), at(30, 17)))
    }
    @Test fun theReminderSaysThePortion() {
        val girl = Outside.faceOf(saved("student-girl", "today"))
        assertEquals("وِردكِ ينتظركِ" to "الكهف ٥٤–٦١", Remind.words(girl)); assertEquals("وِردك ينتظرك" to "دقائق قليلة تكفي.", Remind.words(Outside.faceOf(saved("student", "today")))); assertEquals("وِردك ينتظرك" to "دقائق قليلة تكفي.", Remind.words(null))
        assertEquals("حلقتك تنتظرك" to "راجع المقرّر قبل اللقاء.", Remind.words(Outside.faceOf(saved("teacher", "today")))); assertEquals("وِرد اليوم ينتظركم" to "دقائق قليلة تكفي.", Remind.words(Outside.faceOf(saved("parent", "home"))))
        assertEquals("ذكّرني بوِردي", Remind.ask(saved("student", "home").o("shell"))); assertEquals("ذكّريني بوِردي", Remind.ask(saved("student-girl", "home").o("shell"))); assertEquals("ذكّرني بوِرد ابني", Remind.ask(saved("parent", "home").o("shell"))); assertEquals("ذكّرني بالحلقة", Remind.ask(saved("teacher", "home").o("shell")))
    }
    @Test fun theReminderKeepsQuietOnceTheWirdIsFinished() {
        val zone = java.time.ZoneId.of("Asia/Amman"); fun at(day: Int, hour: Int, minute: Int = 0) = java.time.ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
        val due = at(30, 17); fun quiet(face: JsonObject?, kept: Long = at(30, 12)) = Remind.finished(face, kept, due)
        fun hers(change: (JsonObject) -> Unit) = Outside.faceOf(saved("student-girl", "today").also { d -> change(d.o("screen")!!.a("blocks").first { it.s("type") == "steps" }) })
        fun stepped(n: Int) = hers { steps -> steps.a("steps").forEachIndexed { i, step -> step.addProperty("state", if (i < n) "done" else "next") } }
        assertFalse(quiet(hers { })); assertFalse(quiet(stepped(2))); assertTrue(quiet(stepped(3))); assertFalse(quiet(null))
        val ready = hers { it.addProperty("ready", "أنتِ مستعدّة، بارك الله فيكِ") }; assertTrue(quiet(ready))
        // Read at home with no steps: the only word there is of a matn, whose steps are none.
        assertTrue(quiet(hers { it.o("secondary")!!.addProperty("done", true) })); assertTrue(quiet(hers { it.add("steps", com.google.gson.JsonArray()); it.o("secondary")!!.addProperty("done", true) })); assertFalse(quiet(hers { it.add("steps", com.google.gson.JsonArray()) }))
        // Only the same day of Amman's: from its midnight, wherever the phone is.
        assertFalse("kept yesterday", quiet(ready, at(29, 23, 59))); assertTrue(quiet(ready, at(30, 0, 1)))
        // Heard today: finished when nothing is left to prepare, and not when the next portion waits.
        fun his(blocks: String) = Outside.faceOf(json("""{"shell":{"home":"today","tabs":[{"id":"today"},{"id":"mushaf"}]},"screen":{"id":"today","blocks":[$blocks]}}"""))
        val next = """{"type":"steps","eyebrow":"استعدّ للقاء الأحد","title":"الملك ١–٥","steps":[{"label":"استمع","state":"now"}]}"""
        assertTrue(quiet(his("""{"type":"verdict"}"""))); assertFalse(quiet(his("""{"type":"verdict"},$next"""))); assertFalse(quiet(his("""{"type":"empty","icon":"book"}""")))
        // The parent of one child, once the child was heard and nothing is left for home; of two, it still rings. The teacher's always does.
        fun home(blocks: String) = Outside.faceOf(json("""{"shell":{"home":"home","tabs":[{"id":"home"},{"id":"alerts"}]},"screen":{"id":"home","blocks":[$blocks]}}"""))
        val need = """{"type":"note","icon":"listen","text":"يراجع الملك ١–٥","action":{"label":"سمّعوا له في البيت","action":{"type":"recite","target":{"label":"الملك ١–٥"}}}}"""
        assertFalse(quiet(Outside.faceOf(saved("parent", "home")))); assertTrue(quiet(home("""{"type":"verdict"}"""))); assertFalse(quiet(home("""{"type":"verdict"},$need"""))); assertFalse(quiet(home("""{"type":"kids","items":[{"name":"بشر","selected":true},{"name":"لينا"}]},{"type":"verdict"}""")))
        assertFalse(quiet(Outside.faceOf(saved("teacher", "today"))))
        // The day after, it rings and does not name what was already read.
        assertEquals("وِردكِ ينتظركِ" to "دقائق قليلة تكفي.", Remind.words(ready)); assertEquals("وِردكِ ينتظركِ" to "الكهف ٥٤–٦١", Remind.words(stepped(2)))
    }
    @Test fun newsIsWhatGrewSinceItWasSeen() {
        val home = News.counts(saved("parent", "home")); assertEquals(1, home["tab:home"]); assertEquals(0, home["tab:file"]); assertNull(home["wait:home"])
        assertTrue(News.grew(home + ("tab:home" to 0), home)); assertFalse(News.grew(home, home)); assertFalse("it was read elsewhere", News.grew(home + ("tab:home" to 3), home)); assertFalse("never looked at before", News.grew(emptyMap(), home))
        // The family's notices: all of them new, some of them, and none.
        val rows = """{"type":"rows","rows":[{"id":"a"},{"id":"b"}]}"""; val seenButton = """{"type":"buttons","items":[{"label":"علّمها مقروءة","action":{"type":"command","name":"markSeen","args":[]}}]}"""
        fun notices(blocks: String): Int? = News.counts(json("""{"screen":{"id":"alerts","blocks":[$blocks]}}"""))["wait:alerts"]
        assertEquals(2, notices("$rows,$seenButton")); assertEquals(0, notices(rows)); assertEquals(1, notices("""{"type":"section","title":"الجديد"},{"type":"rows","rows":[{"id":"c"}]},{"type":"section","title":"السابق"},$rows,$seenButton"""))
        // The teacher's tabs carry no number: what waits for them on their own screen is counted, for each halaqa by itself.
        assertEquals(5, News.counts(saved("teacher", "today"))["wait:today:h-asim"]); assertEquals(0, News.counts(saved("teacher", "today|halaqa=h-nafi"))["wait:today:h-nafi"])
        assertTrue(News.quiet(22 * 60 + 30)); assertTrue(News.quiet(3 * 60)); assertFalse(News.quiet(6 * 60 + 30)); assertFalse(News.quiet(22 * 60 + 29))
    }
    @Test fun theHarvestIsReadFromTheScreens() {
        assertEquals(listOf("٤ أجزاء", "١٤٦ ثمرةً", "١١ وساماً", "البذرة"), gatheredIn(blocks("student", "garden")).map { it.said })
        gatheredIn(blocks("student-girl", "garden")).let { hers -> assertEquals(listOf("١٥ جزءاً", "١٤٢ ثمرةً", "٨ أوسمة", "البذرة"), hers.map { it.said }); assertEquals("حفظتِ من كتاب الله", hers[0].top); assertEquals("و٩٠٪ من الجزء الذي بعده", hers[0].sub) }
        gatheredIn(blocks("parent", "file")).let { his -> assertEquals(listOf("٤ أجزاء", "٩٤٪", "٨٥ من ١٠٠", "٧ لقاءات"), his.map { it.said }); assertEquals("و٤٧٪ من الجزء ٥", his[0].sub); assertEquals(0.94f, his[1].share, 0.001f) }
        val book = harvestOf("ملف بشر", blocks("parent", "file"))!!; assertEquals("بشر", book.s("name")); assertTrue(book.b("parent")); assertFalse(book.b("girl"))
        assertEquals("حصاد بشر", harvestLine("ملف بشر", blocks("parent", "file"))!!.a("rows")[0].s("title")); assertEquals("حصادي", harvestLine(null, blocks("student", "garden"))!!.a("rows")[0].s("title"))
        // The share is the one the file itself shows, not one less by a rounding of the machine's.
        assertEquals("و٥٧٪ من الجزء ٣", gatheredIn(listOf(json("""{"type":"stats","items":[{"label":"الأجزاء","value":"٢"}]}"""), json("""{"type":"meter","label":"نحو الجزء ٣","value":57,"max":100}""")))[0].sub)
        // Nothing yet, and one thing only, are no book.
        assertNull(harvestOf(null, blocks("student", "today"))); assertNull(harvestOf(null, listOf(json("""{"type":"garden","juz":0,"part":0.4,"wallet":"٠ ثمرة","rank":""}"""))))
        assertEquals(listOf("جزءٌ واحد", "ثمرتان", "وسامٌ واحد"), gatheredIn(listOf(json("""{"type":"garden","juz":1,"wallet":"ثمرتان","rank":""}"""), json("""{"type":"rows","rows":[{"id":"medals","sub":"وسامٌ واحد"}]}"""))).map { it.said })
    }
    @Test fun oneTouchMarksWhoeverHasNoMark() {
        val today = blocks("teacher", "today"); val roll = today.first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")
        // One is present and one is late: only the third is touched, and with his own command.
        val waiting = unmarked(roll); assertEquals(listOf("كريم"), waiting.map { it.name }); assertEquals("setAttendance", waiting[0].command.s("name")); assertEquals("present", waiting[0].command.getAsJsonArray("args")[2].asString)
        assertEquals(2, unmarked(blocks("teacher", "today|halaqa=h-nafi").first { b -> b.s("type") == "rows" }.a("rows")).size)
        val head = faster(today).first { it.s("type") == "section" && it.s("title") == "الحضور" }.o("action")!!; assertEquals("حضر الكلّ", head.s("label")); assertEquals("everyone", head.o("action")!!.s("type")); assertEquals(listOf("NSH-1016"), head.o("action")!!.a("items").map { it.s("id") })
        // Shown at once as present, and then the button has nothing left to do.
        val ahead = marked(today, setOf("NSH-1016")); assertEquals(0, unmarked(ahead.first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")).size); assertNull(faster(ahead).first { it.s("title") == "الحضور" }.o("action"))
        assertEquals(1, unmarked(roll).size)   // the server's own answer is untouched
        // Whoever asked leave for today is not made present, nor whoever was already heard.
        assertEquals(setOf("NSH-1004"), onLeave(today)); assertEquals(0, unmarked(roll, setOf("NSH-1016")).size); assertEquals(0, unmarked(listOf(roll[2].deepCopy().apply { addProperty("trailing", "٩٤") })).size)
        // What puts them back is offered only when the server offers it for every one.
        assertTrue(takenBack(today, listOf("NSH-1004"))!!.single().command.getAsJsonArray("args")[2].isJsonNull); assertNull(takenBack(today, listOf("NSH-1016"))); assertNull(takenBack(today, listOf("NSH-1004", "NSH-1016"))); assertNull(takenBack(today, emptyList())); assertNull("one marked late since would lose that mark", takenBack(today, listOf("NSH-1001")))
        fun came(n: Int, girl: Boolean) = cameSaid(List(n) { Errand("$it", "$it", girl, JsonObject()) })
        assertEquals("حضر ٨", came(8, false)); assertEquals("حضر اثنان", came(2, false)); assertEquals("حضرت ٨", came(8, true)); assertEquals("حضرت واحدة", came(1, true))
    }
    @Test fun oneTouchApprovesThePlansThatWait() {
        val plan = blocks("teacher", "plan"); val head = faster(plan).first { it.s("title") == "ينتظر اعتمادك" }.o("action")!!
        assertEquals("اعتمد الكلّ (٤)", head.s("label")); assertEquals("اعتماد مقرّر ٤ طلاب؟", head.o("action")!!.o("confirm")!!.s("title")); assertEquals(4, head.o("action")!!.a("items").size); assertTrue(head.o("action")!!.a("items").all { it.o("command")!!.s("name") == "approvePlans" })
        // A single plan keeps its own button, and other screens are left as they came.
        assertEquals(1, approvable(plan.first { it.s("type") == "rows" }.a("rows").take(1)).size); assertEquals(blocks("parent", "file"), faster(blocks("parent", "file"))); assertEquals(blocks("teacher", "halaqa"), faster(blocks("teacher", "halaqa")))
    }
    @Test fun theWidgetSaysWhatIsTrueToday() {
        val girl = Outside.told(Outside.faceOf(saved("student-girl", "today")), true); assertEquals("مقرّر اليوم", girl.head); assertEquals("الكهف ٥٤–٦١", girl.line); assertEquals("أمامكِ ٣ خطوات", girl.note); assertEquals(0f, girl.share!!, 0f)
        assertEquals("خطوتان من ٣", Outside.stepsSaid(2, 3, false)); assertEquals("خطوةٌ من ٣", Outside.stepsSaid(1, 3, false)); assertEquals("أتممت خطواتك", Outside.stepsSaid(3, 3, false))
        assertEquals("المقرّر", Outside.told(Outside.faceOf(saved("student", "today")), true).head)
        val parent = Outside.told(Outside.faceOf(saved("parent", "home")), true); assertEquals("بشر", parent.line); assertEquals(listOf("الحضور" to "حضر", "تقرير اليوم" to "لم يصل بعد"), parent.pairs)
        val teacher = Outside.told(Outside.faceOf(saved("teacher", "today")), true); assertEquals("سالم", teacher.line); assertEquals("حضر ٢ من ٣", teacher.note)
        // Yesterday's roll is not told as today's; other screens change nothing; and with no one signed in it asks them in.
        assertTrue(Outside.told(Outside.faceOf(saved("parent", "home")), false).pairs.isEmpty()); assertNull(Outside.faceOf(saved("parent", "file"))); assertEquals("ادخل من التطبيق", Outside.told(null, true).line)
        assertEquals("لم يُسجَّل حضورٌ بعد", Outside.told(json("""{"role":"staff","head":"التالي في الدور","line":"سالم","done":0,"of":12}"""), true).note)
        // On a day with no sitting the next one is named, and no one is counted as missing from it.
        Outside.told(Outside.faceOf(json("""{"shell":{"home":"today","tabs":[{"id":"today"}]},"screen":{"id":"today","blocks":[{"type":"stats","items":[{"label":"حضر","value":"٠","of":"٣"}]},{"type":"note","icon":"calendar","title":"اللقاء القادم الأربعاء"}]}}""")), true).let { assertEquals("اللقاء القادم", it.head); assertEquals("الأربعاء", it.line); assertEquals("", it.note) }
    }
    @Test fun countsAndDaysAreSaidAsArabicSaysThem() {
        assertEquals("ثانيتان", secondsSaid(2)); assertEquals("٤٢ ثانيةً", secondsSaid(42)); assertEquals("دقيقةٌ واحدة", secondsSaid(60)); assertEquals("٣ دقائق و٥ ثوانٍ", secondsSaid(185))
        val zone = java.time.ZoneId.of("Asia/Amman"); val today = java.time.LocalDate.of(2026, 12, 27); fun on(day: Int) = java.time.ZonedDateTime.of(2026, 12, day, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("اليوم", daySaid(on(27), today, zone)); assertEquals("أمس", daySaid(on(26), today, zone)); assertEquals("قبل يومين", daySaid(on(25), today, zone)); assertEquals("قبل ٧ أيام", daySaid(on(20), today, zone)); assertEquals("١ كانون الأول", daySaid(on(1), today, zone))
    }
    @Test fun aSurahKeptOnThePhoneIsReadAsTheNetworkGivesIt() {
        val file = json("""{"audio_url":"https://x/114.mp3","verse_timings":[{"verse_key":"114:1","timestamp_from":0,"timestamp_to":7990,"segments":[[1,0,970],[2,970,2490],[3]]},{"verse_key":"114:2","timestamp_from":7990,"timestamp_to":9000,"segments":null}]}""")
        val surah = reciterOf(file, "file:///114.mp3"); assertEquals(setOf(1, 2), surah.ayahs.keys); assertEquals(2, surah.ayahs[1]!!.words.size); assertEquals(970L, surah.ayahs[1]!!.words[1].second); assertTrue(surah.ayahs[2]!!.words.isEmpty())
        assertEquals(Triple(18054, 18061, 6), Shelf.portionIn(saved("student-girl", "mushaf"))); assertEquals(Triple(18054, 18061, 6), Shelf.portionIn(saved("student-girl", "today"))); assertNull(Shelf.portionIn(saved("student", "mushaf"))); assertNull(Shelf.portionIn(saved("teacher", "today")))
    }
}
