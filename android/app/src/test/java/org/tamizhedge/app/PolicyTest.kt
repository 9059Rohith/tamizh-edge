package org.tamizhedge.app
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class PolicyTest {
    private val day=LocalDate.parse("2026-12-09")
    private fun ask(s:String,p:Proposal?=null,now:Long=1)=decide(s,demoStops,p,now,day)
    @Test fun correction(){
        val first=ask("நாற்பத்தி இரண்டு நாளைக்கு மாற்று").proposal!!
        assertEquals(42,first.id)
        val second=ask("இல்லை இருபத்தி நான்கு",first).proposal!!
        assertEquals(24,second.id)
        assertEquals("2026-12-10",second.day)
        assertTrue(ask("ஆம் உறுதி செய்",second).save)
    }
    @Test fun negative(){
        val old=ask("move 42 tomorrow").proposal
        for(s in listOf("மாற்ற வேண்டாம்","ரத்து செய்ய","don't move 42 tomorrow","no","cancel"," ")){
            val r=ask(s,old)
            assertFalse(r.save);assertNull(r.proposal)
        }
    }
    @Test fun ambiguous(){
        for(s in listOf("move 42 24 tomorrow","move 12 tomorrow","move tomorrow","நாளைக்கு மற்றும்","confirm","delivered 45")){
            val r=ask(s);assertNull(r.proposal);assertFalse(r.save)
        }
    }
    @Test fun timeout(){
        val p=ask("delivered 42").proposal!!
        assertFalse(ask("confirm",p,125000).save)
        assertFalse(ask("confirm",p.copy(version=9)).save)
    }
    @Test fun aliases(){
        for(s in listOf("எத்தனை மீதம்","இன்னும் எத்தன","evlo","எத்தினை","பாக்கி","remaining"))assertTrue(ask(s).en.startsWith("3 "))
        assertTrue(ask("அடுத்த முகவரி என்ன").en.contains("Kumar"))
    }
}
