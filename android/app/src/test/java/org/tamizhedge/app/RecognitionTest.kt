package org.tamizhedge.app

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

/** Actual desktop recognizer output. The prior turn is fixed to isolate each decision. */
class RecognitionTest {
    @Test fun noisyCommandsNeverWriteWithoutAnExactConfirmation() {
        val date = LocalDate.of(2026,12,9)
        val old = Proposal(42,1,"2026-12-10",1)
        val rows = javaClass.getResourceAsStream("/recognition.tsv")!!.bufferedReader().use { it.readLines() }
        val groups = rows.groupBy { it.substringBefore('\t') }
        assertEquals(setOf("clean","20","10","5"),groups.keys)
        for ((snr,items) in groups) {
            val matches = items.map { row ->
                val (_,id,words) = row.split('\t')
                val result = decide(words,demoStops,if (id.toInt()>=3) old else null,2,date)
                if (id!="4") assertFalse(row,result.save)
                if (id=="5") assertNull(row,result.proposal)
                val correct = when(id) {
                    "0" -> result.en.contains("Gandhipuram")
                    "1" -> result.en.startsWith("3 assigned")
                    "2" -> result.proposal?.id==42 && result.proposal.day==old.day
                    "3" -> result.proposal?.id==24 && result.proposal.day==old.day
                    "4" -> result.save && result.proposal==old
                    "5" -> result==cancelled
                    else -> error("Unknown fixture")
                }
                if (!correct) assertEquals(row,unsure,result)
                correct
            }
            println("SNR $snr: "+matches.count{it}+"/6")
            assertEquals(6,items.size)
            assertTrue(matches.count {it}>=mapOf("clean" to 6,"20" to 4,"10" to 4,"5" to 3).getValue(snr))
        }
    }
}
