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
        // One student is a halaqa too; rows that are of no students are not one.
        assertEquals("٩٤", seatsOf(rows.take(1))!!.single().mark); assertNull(seatsOf(emptyList()))
        assertNull(seatsOf(listOf(json("""{"id":"a","title":"a"}"""), json("""{"id":"b","title":"b"}"""))))
        // Whoever asked leave for today is away, unless he came after all; a closed sitting says only who was heard.
        assertEquals(listOf(Place.HEARD, Place.LATE, Place.ABSENT, Place.AWAY), seatsOf(rows, setOf("نبيل", "أنس"))!!.map { it.place })
        assertEquals(listOf(Place.HEARD, Place.WAITING, Place.WAITING, Place.WAITING), seatsOf(rows.map { it.deepCopy().apply { remove("segments") } })!!.map { it.place })
        assertEquals("حضر اثنان من ٤، وسُمّع لواحد", rollSaid(seatsOf(rows)!!)); assertEquals("لم يُسجَّل الحضور بعد", rollSaid(seatsOf(rows.takeLast(1))!!))
        assertEquals(listOf("سالم، سُمّع له، ٩٤", "نبيل، متأخّر", "رامي، غائب", "أنس، لم يحضر بعد"), seatsOf(rows)!!.map { it.said(true) }); assertEquals("أنس", seatsOf(rows)!!.last().said(false))
        assertEquals(false, girlsIn(seatsOf(rows)!!)); assertNull("whose halaqa it is was guessed", girlsIn(emptyList()))
    }
    @Test fun everyoneHasAPlaceRoundTheRug() {
        fun seats(n: Int) = List(n) { Seat("$it", "س$it", "س", false, Place.PRESENT) }
        assertEquals(listOf(96.0), spread(1)); assertEquals(listOf(54.0, 132.0), spread(2)); assertEquals(listOf(34.0, 67.0, 111.0, 143.0), spread(4)); assertEquals(34.0, spread(5).first(), 0.01); assertEquals(143.0, spread(5).last(), 0.01)
        for (n in 1..MOST_FIGURES + 1) {
            val sat = seated(seats(n), "0"); assertEquals(n, sat.size); assertEquals("0", sat.single { it.front }.seat.id); assertEquals('m', sat.single { it.front }.piece)
            assertTrue("$n: someone sits off the rug", sat.all { it.x in -320f..320f && it.y in -160f..150f }); assertEquals(sat.map { it.y }.sorted(), sat.map { it.y })
            // One to the right and one to the left, in the order of the rows; one alone crosses over, where a side would be left the shorter.
            val (right, left) = sat.filter { !it.front }.partition { it.x > 6.5f }; assertTrue("$n", right.size - left.size in 0..1); assertTrue("$n", sat.filter { !it.front }.count { s -> (s.x > 6.5f) != (s.seat.id.toInt() % 2 == 0) } <= 1)
        }
        // Whoever comes to the front, the others keep their sides: the halaqa does not change places at every turn.
        for (n in 3..11) { val sides = (0 until n).map { front -> sidesOf(seats(n), "$front") }; for (id in 0 until n) assertTrue("$n: $id", sides.count { (right, _) -> right.any { it.id == "$id" } != (id % 2 == 0) } <= n / 2 + 1) }
        // Nine: the names of the two by the teacher over their heads, of the two at the foot under their feet; and each figure faces the rug.
        val right = seated(seats(9), "5").filter { !it.front && it.x > 6.5f }
        assertEquals(listOf(Tag.OVER, Tag.OVER, Tag.UNDER, Tag.UNDER), right.map { it.tag }); assertEquals("bdfh", right.joinToString("") { "${it.piece}" }); assertTrue(right.all { it.scale == 0.76f })
        assertTrue(seated(seats(3), null).none { it.front })
        // No name lies on another, whoever sits there and however many they are, on a rug of 336 points; and the words in its middle end before the names beside them.
        val k = 652f / 336f
        for (n in 1..MOST_FIGURES + 1) for (points in listOf(38f, 52f, 78f)) for (front in listOf(null, "0")) {
            if (front == null && n > MOST_FIGURES) continue
            val plates = seated(seats(n), front).filter { !it.front }.map { plateOf(it, points, k) }
            for (a in plates.indices) for (b in 0 until a) { val one = plates[a]; val two = plates[b]; assertTrue("$n of $points: two names lie on each other", kotlin.math.abs(one.x - two.x) >= (one.wide + two.wide) / 2 - 1f || kotlin.math.abs(one.top - two.top) >= NAME_HIGH * k - 1f) }
            assertTrue(plates.all { kotlin.math.abs(it.x) + it.wide / 2 <= 342.5f }); assertTrue(middleRoom(plates, -84f, -47f, k, 181f) >= 60f)
        }
        for (n in listOf(11, 19, 28)) { val rim = rim(n); assertEquals(n, rim.size); val steps = rim.zipWithNext { a, b -> kotlin.math.hypot(a.first - b.first, a.second - b.second) }; assertTrue("$n beads are not even", steps.max() < steps.min() * 1.15f) }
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

    /* ——— 1.5.0: the homes, the games and the teacher's tools ——— */
    private val sunday = java.time.LocalDate.of(2026, 12, 27)
    private fun block(role: String, key: String, type: String) = blocks(role, key).first { it.s("type") == type }
    private fun after(role: String, key: String, title: String) = blocks(role, key).let { all -> all[all.indexOfFirst { it.s("title") == title } + 1] }

    @Test fun aHomeLosesNothingOfWhatTheServerSends() {
        val more = json("""{"type":"trend","label":"جديد","points":[1,2]}"""); val head = json("""{"type":"section","title":"قسمٌ جديد"}"""); val rows = json("""{"type":"rows","rows":[{"id":"x","title":"سطرٌ جديد"}]}""")
        val pack = Pack(blocks("student-girl", "today") + listOf(head, rows, more))
        assertEquals("لينا", pack.one("hero")!!.s("name")); assertEquals(2, pack.part("أنشطة الأسبوع")!!.rows.size); assertEquals(2, pack.part("حلقتي", "mates")!!.body.a("items").size); assertNull(pack.part("حلقتي", "mates")); assertNull(pack.one("verdict")); assertEquals("الكهف ٥٤–٦١", pack.one("steps")!!.s("title"))
        // What no one asked for is left, whole and in its order.
        assertEquals(listOf(head, rows, more), pack.rest())
        assertNull("a heading was taken without its rows", Pack(listOf(head, more)).part("قسمٌ جديد"))
    }
    @Test fun theDayIsTheServersOwn() {
        assertEquals(sunday, dayNamed("الأحد ٢٧ كانون الأول ٢٠٢٦")); assertEquals(java.time.LocalDate.of(2027, 5, 3), dayNamed("الاثنين ٣ أيار ٢٠٢٧")); assertNull(dayNamed("الأحد")); assertNull(dayNamed(null)); assertNull(dayNamed("الأحد ٣١ شباط ٢٠٢٧"))
        assertEquals("الأحد ٢٧ كانون الأول", dayLine("الأحد ٢٧ كانون الأول ٢٠٢٦")); assertEquals("الأحد ٢٧ كانون الأول", dayLine("الأحد ٢٧ كانون الأول"))
        assertEquals(0, daysOn("اليوم", sunday)); assertEquals(2, daysOn("الثلاثاء", sunday)); assertEquals("the same day of the week is a week away", 7, daysOn("الأحد", sunday)); assertNull(daysOn("بعد غد", sunday))
    }
    @Test fun theWeekSaysWhatIsComing() {
        val hero = block("student-girl", "today", "hero"); val circle = circleIn(blocks("student-girl", "today").first { it.s("title") == "حلقتي" }.s("sub"))!!; val activities = after("student-girl", "today", "أنشطة الأسبوع").a("rows")
        assertEquals("حلقة عائشة · أ. دانا الافتراضي", circle.line); assertEquals("اليوم", circle.day)
        val dues = agendaOf(hero.s("text"), circle, true, false, activities, sunday)
        assertEquals(listOf("اليوم" to "حلقتكِ في قاعة الهدى", "اليوم" to "أساسيات الإسعافات الأولية", "الثلاثاء" to "جلسة: صحبة القرآن طول العمر"), dues.map { it.day to it.what }); assertEquals("مع أ. دانا الافتراضي", dues[0].where)
        // With no meeting today the next one is said; a lesson with no day of its own is last; what the sky has said is not said again.
        val lesson = json("""{"id":"l","title":"شاهد: أحكام النون","sub":"درسٌ مصوّر","icon":"play","action":{"type":"video"}}""")
        val later = agendaOf(null, Circle("حلقة عاصم", "الاثنين", "الشيخ فارس"), false, false, listOf(lesson) + activities, sunday); assertEquals(listOf("اليوم", "الاثنين", "الثلاثاء", ""), later.sortedBy { daysOn(it.day, sunday) ?: 99 }.map { it.day }); assertEquals("حلقتك", later[0].what); assertEquals("مع الشيخ فارس", later[0].where); assertEquals("play", later.last().icon)
        assertEquals(2, agendaOf(hero.s("text"), circle, true, true, activities, sunday).size)
        assertEquals(mapOf(0 to "halaqa", 2 to "flag"), weekMarks(setOf("اليوم"), activities, sunday)); assertEquals(mapOf(0 to "flag", 1 to "halaqa", 2 to "flag"), weekMarks(setOf("الاثنين"), activities, sunday))
        assertEquals("قرأتَ الخميس والسبت. حلقتك اليوم. نشاطٌ الثلاثاء", weekSaid(listOf(-3, -1), mapOf(0 to "halaqa", 2 to "flag"), sunday, false))
        assertEquals("حلقتك اليوم" to "في القاعة ١، مع الشيخ فارس النموذجي", meetingSplit(block("student", "today", "hero").s("text"))); assertNull(meetingSplit("لا لقاء")); assertNull(meetingSplit(null))
    }
    @Test fun aDayHeReadOnIsNotTakenFromTheStepsAlreadyDone() {
        fun hers(change: (JsonObject) -> Unit) = saved("student-girl", "today").also { d -> change(d.o("screen")!!.a("blocks").first { it.s("type") == "steps" }) }
        assertNull(ReadDays.saidBy(hers { })); assertNull("the practice of two days ago was counted as today's", ReadDays.saidBy(hers { s -> s.a("steps").forEach { it.addProperty("state", "done") }; s.addProperty("ready", "أنتِ مستعدّة") }))
        assertEquals(sunday, ReadDays.saidBy(hers { it.o("secondary")!!.addProperty("done", true) })); assertNull(ReadDays.saidBy(saved("teacher", "today"))); assertNull(ReadDays.saidBy(saved("student", "garden")))
        assertEquals(setOf("2026-12-27"), ReadDays.read("2026-12-27,x,")); assertTrue(ReadDays.read(null).isEmpty())
    }
    @Test fun aPortionIsFoundByItsName() {
        for (span in listOf(48001..48005, 18054..18061, 71028..72002, 105001..106004, 67005..67005, 3195..4006, 18109..19016)) assertEquals(passageName(span.first, span.last), span, passageIn(passageName(span.first, span.last)))
        for (s in 1..114) assertEquals(s * 1000 + 1..s * 1000 + AYAH_COUNTS[s - 1], passageIn(spanName(s, 1, AYAH_COUNTS[s - 1])))
        for (name in listOf("تحفة الأطفال ٢٤–٢٥", "الجزرية، البيت ٥", "الملك ٩٠", "الملك ٥–٣", "", "النبأ – ؟")) assertNull(name, passageIn(name)); assertNull(passageIn(null))
        val sources = sourcesIn(challengeRoute(block("student-girl", "today", "steps")).native); assertEquals(listOf("حفظ" to 18054..18061, "مراجعة" to 18109..19016), sources.map { it.kind to it.passage })
        // Once every step is done the server sends no action: the portion is known by its name alone.
        assertEquals(18054..18061, sourcesIn(challengeRoute(block("student-girl", "today", "steps").apply { remove("primary"); remove("items") }).native).single().passage); assertTrue(sourcesIn(challengeRoute(null).native).isEmpty())
    }
    @Test fun theFamilysSentenceIsTrue() {
        val stats = block("parent", "home", "stats"); fun came(word: String) = stats.deepCopy().apply { a("items")[0].addProperty("value", word) }
        val heard = json("""{"type":"verdict","big":"٩٥","title":"ممتاز مرتفع · ٥ علامات"}"""); val absence = json("""{"type":"note","tone":"warn","title":"غاب بشر الأحد","text":"أخبروا المعلّم بالسبب بضغطتين."}""")
        assertEquals("حضر اليوم، وتقريره لم يصل بعد.", sentenceOf(stats, null, null, false).text); assertEquals("حضرت اليوم، وتقريرها لم يصل بعد.", sentenceOf(came("حضرت"), null, null, true).text)
        sentenceOf(stats, heard, null, false).let { assertEquals("حضر اليوم، ودرجته ٩٥: ممتاز مرتفع، ٥ علامات.", it.text); assertEquals("٩٥", it.bold) }
        // With the marks hidden, the figure beside it is of slips and is never said as a mark.
        sentenceOf(stats, heard.deepCopy().apply { remove("big") }, null, false).let { assertEquals("حضر اليوم. ممتاز مرتفع، ٥ علامات.", it.text); assertNull(it.bold) }
        sentenceOf(came("غاب"), null, absence, false).let { assertEquals("غاب بشر الأحد. أخبروا المعلّم بالسبب بضغطتين.", it.text); assertTrue(it.ofAbsence) }; assertFalse(sentenceOf(stats, null, absence, false).ofAbsence)
        assertEquals("غابت اليوم.", sentenceOf(came("غابت"), null, null, true).text); assertEquals("مستأذنٌ اليوم.", sentenceOf(came("مستأذن"), null, null, false).text); assertEquals("لم يُسجَّل حضورها اليوم بعد.", sentenceOf(came("لم يُسجّل الحضور بعد"), null, null, true).text); assertEquals("لا لقاء اليوم.", sentenceOf(null, null, null, false).text)
        assertEquals("التدقيق الأولي: نراجع البيانات", stageSaid(json("""{"items":[{"label":"استلام الطلب","state":"done"},{"label":"التدقيق الأولي","state":"now","text":"نراجع البيانات"}]}"""), null).text); assertEquals("الطلب مغلق", stageSaid(json("""{"items":[]}"""), "الطلب مغلق").text)
        // A son or a daughter: by what the server says, and never guessed.
        val leave = blocks("parent", "home").flatMap { it.a("rows") }.first { it.s("id") == "leave" }
        assertEquals(false, daughterIn(null, leave, null)); assertEquals(true, daughterIn(json("""{"girl":true}"""), leave, null)); assertEquals(true, daughterIn(null, json("""{"sub":"لن تحضر لقاءً قادماً؟"}"""), null)); assertNull(daughterIn(null, null, null))
    }
    @Test fun whatStandsBesideTheFamilysHomeIsRead() {
        assertEquals("أحسن اليوم، ونوصي بإعادة المراجعة مرّتين." to "الآن", wordIn(saved("parent", "alerts").o("screen"), "بشر")); assertNull(wordIn(saved("parent", "alerts").o("screen"), "لينا")); assertNull(wordIn(null, "بشر"))
        val days = meetingsIn(saved("parent", "notebook").o("screen"), sunday); assertEquals(listOf("٩٣", "٩١", "٨٦", "٩٢", "٩٥"), days.before.map { it.s("trailing") }); assertEquals("2026-12-27", days.today!!.s("id")); assertEquals(3, meetingsIn(saved("parent", "notebook").o("screen"), sunday, 3).before.size)
        assertTrue(meetingsIn(null, sunday).before.isEmpty()); assertNull(meetingsIn(null, null).today)
        assertEquals("طلبٌ واحدٌ بانتظاركم", waitingSaid(1)); assertEquals("طلبان بانتظاركم", waitingSaid(2)); assertEquals("٣ طلباتٍ بانتظاركم", waitingSaid(3)); assertEquals("٢٤ طلباً بانتظاركم", waitingSaid(24))
        assertEquals(3 to 10, placesIn("٣/١٠")); assertNull(placesIn("٣")); assertNull(placesIn(null))
        val roll = after("teacher", "today", "الحضور").a("rows"); val touched = touchedRoll(roll, mapOf("NSH-1016" to "حاضر", "NSH-1004" to "حاضر"))
        assertEquals(listOf(Place.WAITING, Place.LATE, Place.PRESENT), seatsOf(touched)!!.map { it.place }); assertEquals("the server's own answer was changed", Place.WAITING, seatsOf(roll)!!.last().place)
    }
    @Test fun theDrawIsFair() {
        val pool = listOf("a", "b", "c", "d")
        for (seed in 0..30) {
            val random = kotlin.random.Random(seed); var drawn = emptyList<String>(); val said = ArrayList<String>()
            repeat(12) { val (who, now) = lot(pool, drawn, random)!!; assertTrue("$who twice running", who != said.lastOrNull()); said += who; drawn = now }
            // Everyone once before anyone twice.
            assertEquals(pool, said.take(4).sorted())
        }
        assertEquals("a", lot(listOf("a"), listOf("a"), kotlin.random.Random(1))!!.first); assertNull(lot(emptyList(), listOf("a"), kotlin.random.Random(1)))
        assertEquals(9, passes(pool, "c").size); assertEquals("c", passes(pool, "c").last()); assertTrue(passes(pool, "c").zipWithNext().all { (x, y) -> x != y })
        // Present or late, with something to recite, and not heard yet.
        val roll = after("teacher", "today", "الحضور").a("rows"); assertEquals(listOf("سالم"), drawable(roll).map { it.s("title") }); assertTrue(drawable(roll.map { it.deepCopy().apply { addProperty("trailing", "٩٤") } }).isEmpty())
        assertEquals("كريم، ووائل، وأنس، وهاني", namesSaid(listOf("كريم", "وائل", "أنس", "هاني"))); assertEquals("سالم", namesSaid(listOf("سالم")))
        assertEquals("NSH-1001", firstRecite(saved("teacher", "student/NSH-1001").o("screen"))!!.s("studentId")); assertNull(firstRecite(null))
        assertEquals("٢:٤٠", clockSaid(160_000)); assertEquals("٠:٠١", clockSaid(300)); assertEquals("٥:٠٠", clockSaid(300_000)); assertEquals("٠:٠٠", clockSaid(0))
    }
    private val twins by lazy { Twins(json(java.io.File("src/main/assets/twins.json").readText())) }
    private fun verses(span: IntRange) = codesOf(span.first, span.last).map { code -> Verse(code, pageOf(code), book[Games.lineOf(code)].map { w -> w.split('|').let { Token(it[0], it[0], it) } }, "") }
    @Test fun noWrongAnswerEverMisleads() {
        assertEquals(0, Games.lineOf(1001)); assertEquals(6235, Games.lineOf(114006)); assertTrue(twins.alike(2003, 8003)); assertTrue("asked one way only", twins.alike(8003, 2003)); assertFalse(twins.alike(48001, 48002))
        for (span in listOf(48001..48005, 67001..67012, 55001..55030, 108001..108003, 18054..18061)) for (seed in 0..5) {
            val all = verses(span); val quests = Games(all, book, twins, kotlin.random.Random(seed)).five(); val about = "$span/$seed"
            assertEquals(about, 5, quests.size)
            for (q in quests) when (q) {
                is OrderQuest -> { assertEquals(about, (q.first until q.verse.words.size).toList(), q.tiles.sorted()); assertTrue(about, q.tiles.size in 3..6 && q.tiles.map { q.verse.plain[it] } != q.tiles.sorted().map { q.verse.plain[it] }) }
                is FillQuest -> {
                    val right = q.verse.words[q.gap]; val fits = Games.fitting(book, q.verse.words.map { it.forms }, q.gap); val wrong = q.choices.filterIndexed { i, _ -> i != q.right }
                    assertTrue(about, q.gap > 0 && right.plain.length > 2 && q.choices[q.right].token === right && q.choices.size == 3 && right.forms.any { it in fits })
                    assertTrue("$about: ${right.plain} beside ${wrong.map { it.token.plain }}", wrong.none { c -> Games.resembles(c.token, right) || c.token.forms.any { it in fits } } && !Games.resembles(wrong[0].token, wrong[1].token))
                }
                is NextQuest -> { val right = q.choices[q.right]; assertEquals(about, q.verse.code + 1, right.code); assertTrue(about, q.choices.size == 3 && q.choices.filter { it !== right }.none { twins.alike(it.code, right.code) || it.plain.take(3) == right.plain.take(3) || it.plain == right.plain }) }
            }
        }
        // An ayah said again and again has no one ayah after it.
        val rahman = Games(verses(55013..55030), book, twins, kotlin.random.Random(3)); assertNull(rahman.next(verses(55013..55013)[0])); assertTrue(rahman.next(verses(55014..55014)[0]) != null)
        // Of a long ayah only its last five words are taken out, and of a short one as many as two rows hold.
        val games = Games(verses(48001..48005), book, twins, kotlin.random.Random(3)); assertEquals(5, games.order(verses(48004..48004)[0])!!.tiles.size); assertEquals(0, games.order(verses(48001..48001)[0])!!.first); assertNull(games.order(verses(112002..112002)[0]))
        assertTrue(Games.resembles(Token("", "", listOf("السكينه")), Token("", "", listOf("والسكينه")))); assertFalse(Games.resembles(Token("", "", listOf("نصرا")), Token("", "", listOf("عزيزا"))))
    }
    @Test fun anAyahAloneIsStillAskedAbout() {
        // Of a page that holds one ayah the words to choose from are its own.
        val all = verses(2282..2282); val quests = Games(all, book, twins, kotlin.random.Random(2)).five(); assertTrue(quests.map { it.kind }.toString(), quests.size >= 2 && quests.any { it is FillQuest })
    }
    @Test fun aMarkThatWaitsStaysWhereItWasPut() {
        val answer = saved("teacher", "today"); val args = com.google.gson.JsonArray().apply { add("NSH-1016"); add("2026-12-27"); add("absent"); add("الشيخ فارس") }
        fun roll(data: JsonObject) = data.o("screen")!!.a("blocks").first { b -> b.s("type") == "rows" && seatsOf(b.a("rows")) != null }.a("rows")
        val kept = keptMark(answer, args); assertEquals(Place.ABSENT, seatsOf(roll(kept))!!.last().place); assertEquals("the server's own answer was changed", Place.WAITING, seatsOf(roll(answer))!!.last().place)
        // The choice that is on offers to take itself away.
        assertTrue(roll(kept).last().a("segments").first { it.b("selected") }.o("action")!!.getAsJsonArray("args")[2].isJsonNull)
        // Opened again with no network, what waits on the phone to be sent is still there; a mark of another day is not put on this one.
        fun sent(day: String) = listOf(JsonObject().apply { addProperty("name", "setAttendance"); add("args", args.deepCopy().apply { set(1, com.google.gson.JsonPrimitive(day)) }) })
        assertEquals(Place.ABSENT, seatsOf(roll(withWaiting(answer, sent("2026-12-27"))))!!.last().place); assertEquals(Place.WAITING, seatsOf(roll(withWaiting(answer, sent("2026-12-20"))))!!.last().place)
        args.set(2, com.google.gson.JsonNull.INSTANCE); assertEquals(Place.WAITING, seatsOf(roll(keptMark(kept, args)))!!.last().place)
    }
    @Test fun aShortPassageBringsItsNeighbours() {
        val page = verses(112001..114006); assertEquals(listOf(112001, 112002, 112003, 112004), widened(page, 112001..112004).map { it.code }); assertEquals(5, widened(page, 113005..113005).size); assertTrue(widened(page, 113005..113005).any { it.code == 113005 })
        assertEquals(listOf(0, 0, 1, 1, 2), Games.linesOf(listOf(40f, 40f, 40f, 40f, 90f), 8f, 100f)); assertEquals(listOf(0), Games.linesOf(listOf(400f), 8f, 100f))
        assertEquals("أتممتَ خمسة", finishedSaid(5, false)); assertEquals("أتممتِ سؤالين", finishedSaid(2, true)); assertEquals("أعدهما مرّةً", againSaid(2, false)); assertEquals("أعيديها مرّةً", againSaid(3, true)); assertEquals("آيتان تحتاجان مرّةً أخرى", needSaid(2)); assertEquals("٣ آياتٍ تحتاج مرّةً أخرى", needSaid(3))
    }
}
