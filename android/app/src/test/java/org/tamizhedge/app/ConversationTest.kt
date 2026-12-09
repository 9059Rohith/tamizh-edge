package org.tamizhedge.app

import org.junit.Assert.*
import org.junit.Test

class ConversationTest {
    private fun ask(text:String, f:Focus?=null, t:Long=500) =
        converse(text,demoStops,null,f,t)

    @Test fun regionalWordings(){
        for(s in listOf("அடுத்த இடம் எங்குங்க", "எங்கிட்டு போகணும்", "எவிடே", "எங்கை",
            "எங்கன", "engittu", "engana", "evide", "எங்கய்யா", "எங்கேங்க", "எங்கண",
            "அடுத்த முகவரி சொல்லுங்கோ","அட்ரஸ் சொல்லுப்பா","adutha address sollunga"))
            assertEquals(s,"place42",ask(s).key)
        for(s in listOf("எத்தினை","இன்னும் எம்புட்டு","எத்தர","எம்பூட்டு பாக்கி","எத்தனைங்க",
            "இன்னும் எவ்ளவு","மிச்சமிருக்கு","ethinai","emputtu", "ethanainga", "baakki"))
            assertEquals(s,"count3",ask(s).key)
    }

    @Test fun multiTurn(){
        var turn=ask("next")
        for((s,k) in listOf("யாருக்கு கொடுக்கணும்" to "who42","எத்தனை மணிக்கு" to "time42",
            "அதுக்கப்புறம் எங்க" to "place24","யாரிட்ட" to "who24","after that" to "place44",
            "when" to "time44","then" to "end")){
            turn=ask(s,turn.focus)
            assertEquals(s,k,turn.key)
            assertFalse(turn.answer.save)
        }
    }
    @Test fun staleFocus(){
        val f=ask("next").focus!!
        assertEquals("focus",ask("when",f,120501).key)
        assertEquals("focus",ask("who",f.copy(version=4)).key)
        assertEquals("focus",ask("எத்தனை மணிக்கு").key)
        assertEquals("time24",ask("order 24 time",f).key)
        assertEquals("who42",ask("who ௪௨").key)
        assertEquals("unclear",ask("who 24 42",f).key)
    }
    @Test fun readOnlyFollowUps(){
        val f=ask("next").focus
        for(s in listOf("move tomorrow","delivered","confirm","yes","cancel","இல்லை","who 24 42")){
            val a=ask(s,f).answer
            assertFalse(s,a.save)
            assertNull(s,a.proposal)
        }
    }
    @Test fun noWrongCustomer(){
        val stops=demoStops.map{it.copy(name="Changed")}
        assertEquals("unclear",converse("next",stops,null,null).key)
        assertEquals("unclear",converse("who 42",stops,null,null).key)
    }
    @Test fun regionalChangesRequireConsent(){
        for(s in listOf("42 naalaiku maathungo","42 நாளைக்கு மாத்திப்புடு","42 நாளைக்கு மாத்திடுங்கோ")){
            val a=ask(s).answer
            assertEquals(s,42,a.proposal?.id)
            assertFalse(a.save)
            for(no in listOf("மாத்தாதீங்கோ","வேணாமுங்க","maathathe","venanga","வேண்டாம்"))
                assertEquals(cancelled,converse(no,demoStops,a,null,501).answer)
        }
    }
    @Test fun endpoint(){
        val e=PauseDetector()
        repeat(16){assertFalse(e.accept(ShortArray(1600),1600))}
        repeat(5){assertFalse(e.accept(ShortArray(1600){800},1600))}
        repeat(8){assertFalse(e.accept(ShortArray(1600),1600))}
        assertTrue(e.accept(ShortArray(1600),1600))
    }
    @Test fun sampleRecognition(){
        val rows=javaClass.getResourceAsStream("/variants.tsv")!!.bufferedReader().readLines()
        assertEquals(20,rows.size)
        for(row in rows){
            val (id,key,text)=row.split("\t")
            val outcome=ask(text,if(id.toInt() in 13..15)Focus(42,1,100) else null)
            assertEquals(row,key,outcome.key)
            assertNull(outcome.answer.proposal)
        }
    }
}
