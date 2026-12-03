package com.poupoutch.cnsnn.core

import java.time.Instant

/** Official totals of one player (`leaderboard/{uid}`), only ever moved by the security rules' checks. */
data class LeaderboardEntry(
    val uid: String,
    val username: String,
    val played: Int,
    val wins: Int,
    val streak: Int,
    val bestStreak: Int,
    val bestTimeMs: Int?,
    val lastWinDay: String,
    /** This month's tally (DailyScore.Month); zeros for a line from before monthly totals. */
    val month: Int = 0,
    val monthSaved: Int = 0,
    val monthPlayed: Int = 0,
    /** This week's tally (DailyScore.Week); zeros for a line from before the weekly ranking. */
    val week: Int = 0,
    val weekFound: Int = 0,
    /** Total time of the words found this week, hint minutes included. */
    val weekTimeMs: Int = 0,
    val weekPlayed: Int = 0,
    /** Streak freezes (1.6, [Freeze]); null on a line written by an older app. */
    val freezes: Int? = null,
    /** Days saved by a spent freeze. */
    val frozen: List<String> = emptyList(),
    /** The colour chosen in Profil (1.7, `Palette.avatars`); null on a line written by an older app. */
    val avatar: Int? = null,
    /** The sign chosen in Profil (1.7, AvatarSign); null for the pseudo's initial. */
    val sign: String? = null,
) {
    /** The stored streak counts while the last win is today or yesterday, or a freeze can still cover the gap. */
    fun currentStreak(at: Instant = Instant.now()): Int {
        val today = DailySchedule.key(at)
        return if (lastWinDay == today || lastWinDay == DailySchedule.shift(today, -1) || Freeze.use(freezes ?: 0, lastWinDay, today) > 0) streak else 0
    }
    /** Days counted as played for the Mot d'or: those saved by a freeze, and those a win today would save ([lostToday]: not any more). */
    fun frozenDays(today: String, lostToday: Boolean = false): Set<String> =
        frozen.toSet() + (if (lostToday) emptyList() else Freeze.days(Freeze.use(freezes ?: 0, lastWinDay, today), today))
    val successRate: Double get() = if (played == 0) 0.0 else wins.toDouble() / played
    val monthTally: DailyScore.Month get() = DailyScore.Month(month, monthSaved, monthPlayed)
    val weekTally: DailyScore.Week get() = DailyScore.Week(week, weekFound, weekTimeMs, weekPlayed)
    /** This week's tally on `day`, null when not played this week (or only with an older app). */
    fun thisWeek(day: String = DailySchedule.key()): DailyScore.Week? =
        if (week > 0 && week == DailyScore.weekIndex(day)) weekTally else null
    /** Played the Mot du jour in the month of `today` (yyyy-MM-dd). */
    fun playedMonth(today: String = DailySchedule.key()): Boolean = monthPlayed > 0 && month == DailyScore.monthIndex(today)
    /** This month's total time on `today`, null if not played this month (lower is better). */
    fun monthTotalMs(today: String = DailySchedule.key()): Int? =
        if (playedMonth(today)) DailyScore.monthTotal(monthSaved, DailyScore.dayOfMonth(today)) else null

    /**
     * The new totals after one more daily result: same arithmetic as the `tallies` rule in
     * Firebase/firestore.rules, which refuses anything else (`tallyMonth` included). Values only,
     * without the server time. The map replaces the whole line, so an old `points` field goes away.
     */
    companion object {
        /** A caught-up day ([catchUp]) leaves the streak and the best time as they were (firestore.rules `tallies`). */
        fun tally(old: LeaderboardEntry?, uid: String, username: String, day: String, correct: Boolean, timeMs: Int, scoreMs: Int, catchUp: Boolean = false, avatar: Int? = null, sign: String? = null): Map<String, Any?> {
            val lastWin = old?.lastWinDay ?: ""
            val oldStreak = old?.streak ?: 0
            val laterWin = !catchUp && correct && day > lastWin
            val previous = lastWin.isNotEmpty() && DailySchedule.shift(day, -1) == lastWin
            val have = old?.freezes ?: 0
            val use = if (laterWin) Freeze.use(have, lastWin, day) else 0
            val streak = if (catchUp) oldStreak else if (laterWin) (if (previous || use > 0) oldStreak + 1 else 1) else (if (!correct && day > lastWin) 0 else oldStreak)
            val best: Int? = if (!catchUp && correct) minOf(old?.bestTimeMs ?: timeMs, timeMs) else old?.bestTimeMs
            val month = DailyScore.tally(old?.monthTally ?: DailyScore.Month(), day, scoreMs)
            // The week's ranking (`tallyWeek`): without it the line drops out of the week's ranking.
            val week = DailyScore.tally(old?.weekTally ?: DailyScore.Week(), day, correct, scoreMs)
            return mapOf(
                "uid" to uid, "username" to username, "played" to (old?.played ?: 0) + 1,
                "wins" to (old?.wins ?: 0) + (if (correct) 1 else 0), "streak" to streak, "bestStreak" to maxOf(old?.bestStreak ?: 0, streak),
                "bestTimeMs" to best, "lastWinDay" to if (laterWin) day else lastWin, "lastResult" to day,
                "month" to month.month, "monthSaved" to month.saved, "monthPlayed" to month.played, "monthRank" to month.rank,
                "week" to week.week, "weekFound" to week.found, "weekTimeMs" to week.timeMs, "weekPlayed" to week.played, "weekRank" to week.rank,
                "freezes" to Freeze.after(have, use, laterWin, streak), "frozen" to (old?.frozen.orEmpty() + Freeze.days(use, day)),
            ) + ((avatar ?: old?.avatar)?.let { mapOf("avatar" to it) } ?: emptyMap()) +
                // The sign follows the player's current choice (none: the initial); without a colour, the line's own.
                ((if (avatar == null) old?.sign else sign)?.let { mapOf("sign" to it) } ?: emptyMap())
        }
    }
}

/**
 * Where a finished daily result stands among today's players, suspended ones left out as in the ranking.
 * [players] ("3e sur 4"): after a found word, everyone who played today's word (found, revealed or lost),
 * like the Classement tile; after a loss, those who found it. [tried] counts everyone who played.
 */
data class DailyStanding(val rank: Int?, val players: Int, val beatenPercent: Int?, val tried: Int = players) {
    /**
     * What the end of a found Mot du jour celebrates, always something positive (nobody gets a « 90e sur 90 »): the place
     * for the faster half (everyone under 20 players), the share of players beaten up to the 75 % mark, then « Bien joué ! »
     * with the time and the streak. Same as the iPhone's DailyStanding.reveal.
     */
    sealed interface Reveal { data object Place : Reveal; data class Beaten(val percent: Int) : Reveal; data object Bravo : Reveal }
    val reveal: Reveal
        get() {
            val rank = rank ?: return Reveal.Bravo
            if (players < 20 || rank * 2 <= players) return Reveal.Place
            val beaten = beatenPercent
            if (rank * 4 <= players * 3 && beaten != null && beaten > 0) return Reveal.Beaten(beaten)
            return Reveal.Bravo
        }

    /** "Top X %" badge among today's players, rounded up to 1, 5, 10, 25 or 50 %. Null for number 1 and the slower half. */
    val topPercent: Int?
        get() {
            if (rank == null || rank <= 1 || players <= 1) return null
            val share = rank * 100.0 / players
            return listOf(1, 5, 10, 25, 50).firstOrNull { share <= it }
        }
}

/** One line of the friends ranking: the player's totals and today's Mot du jour, when played. */
data class FriendStanding(
    val uid: String,
    val username: String,
    /** This week's words found and time, null when not played this week. */
    val week: DailyScore.Week?,
    val streak: Int,
    val today: Attempt?,
    val todayWrong: Int? = null,
    /** Today's official time, the hint minute included. */
    val todayScoreMs: Int? = null,
    val todayHint: Boolean = false,
    /** The colour chosen in Profil, null when unknown (older app). */
    val avatar: Int? = null,
    val sign: String? = null,
) {
    companion object {
        /** Found today first (fastest first), then the others by the week's ranking (none last), then by name. */
        fun ordered(rows: List<FriendStanding>): List<FriendStanding> = rows.sortedWith { a, b ->
            val fa = a.today?.correct == true
            val fb = b.today?.correct == true
            val sa = a.todayScoreMs ?: a.today?.timeMs ?: 0
            val sb = b.todayScoreMs ?: b.today?.timeMs ?: 0
            val wa = a.week?.rank ?: Long.MIN_VALUE
            val wb = b.week?.rank ?: Long.MIN_VALUE
            when {
                fa != fb -> if (fa) -1 else 1
                fa && sa != sb -> sa.compareTo(sb)
                wa != wb -> wb.compareTo(wa)
                else -> a.username.compareTo(b.username, ignoreCase = true)
            }
        }
    }
}
