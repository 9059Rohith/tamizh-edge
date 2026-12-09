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
    @Test fun colloquialCount(){
        for(x in listOf("இன்னும் எம்புட்டு","இன்னும் எத்தினை","எத்தனைங்க பாக்கி","எவ்ளோ மிச்சம்","evvalavu baaki","ethinai remaining","innum evlo")){
            assertTrue(x,ask(x).en.startsWith("3 "))
        }
    }
    @Test fun addressVariants(){
        for(x in listOf("அடுத்த விலாசம்","அடுத்தது எங்கை","அட்ரஸ் எங்கன","adutha address enga","aduthadhu engai","அடுத்தது எங்கிட்டு")){
            assertTrue(x,ask(x).en.contains("Gandhipuram"))
        }
    }
    @Test fun mixedScriptDates(){
        for(x in listOf("௪௨ நாளக்கி மாத்துங்க","order 42 naalaiku maathu","42 நாளைக்கு move","42 நாளைக்கு மாற்றுங்கோ","forty two naalaikku maathunga")){
            assertEquals(x,42,ask(x).proposal?.id)
            assertEquals(x,"2026-12-10",ask(x).proposal?.day)
        }
    }
    @Test fun negativeActionsNeverPropose(){
        for(x in listOf("not delivered 42","42 மாத்தாத நாளைக்கு","42 நாளைக்கு மாற்ற வேணாங்க","42 naalai maathadha","undelivered 42","move 42 day after tomorrow","42 today move tomorrow","no move 42 tomorrow","move next tomorrow","move 0042 tomorrow","42 நாளை மறுநாள் மாற்று")){
            assertNull(x,ask(x).proposal)
        }
    }
    @Test fun repairIsConstrained(){
        val old=ask("move 42 tomorrow").proposal!!
        assertEquals(24,ask("illa order ௨௪",old).proposal?.id)
        for(x in listOf("I paid 24","24 hours","cancel 24","42 24","not 24","24 vendam"))assertNull(x,ask(x,old).proposal)
    }
    @Test fun deliveryRequiresApproval(){
        for(x in listOf("42 குடுத்துட்டேன்","42 கொடுத்திட்டேன்","42 kuduthuten")){
            val a=ask(x)
            assertFalse(a.save);assertEquals(42,a.proposal?.id);assertNull(a.proposal?.day)
            assertTrue(ask("seri",a.proposal).save)
        }
    }
    @Test fun noCarryAcrossDateBoundary(){
        val a=ask("move 42 tomorrow").proposal!!
        assertFalse(decide("confirm",demoStops,a,2,day.plusDays(1)).save)
    }
    @Test fun retiredStopsDoNotCount(){
        val stops=demoStops.map{it.copy(status="Delivered")}
        assertEquals("No assigned stops left today.",decide("next",stops,null).en)
        assertTrue(decide("count",stops,null).en.startsWith("0 "))
    }

    @Test fun personalPhrases(){
        assertEquals(64,aliasKey("my route")!!.length)
        assertEquals(aliasKey("My Route!"),aliasKey("my    route"))
        for(x in listOf("confirm","ஆம்","சரி","cancel","No speech detected","நாளைக்கு ௨௪","order 42","next","count","மாத்தாத"))assertNull(x,aliasKey(x))
    }

    @Test fun explicitCorrection(){
        val old=ask("move 42 tomorrow").proposal
        assertEquals(24,ask("No, 24. Don’t change 42.",old).proposal?.id)
        assertNull(ask("No 24 do not change 44",old).proposal)
        assertNull(ask("No 42 do not change 42",old).proposal)
    }
    @Test fun replayCannotCommit(){
        val a=ask("move 42 tomorrow")
        assertTrue(isReplay("மீண்டும்"))
        assertEquals(a,replay(a,2,day))
        assertNull(replay(a,150000,day).proposal)
        assertFalse(replay(ask("confirm",a.proposal),2,day).save)
        assertNull(replay(a,2,day.plusDays(1)).proposal)
    }
    @Test fun ambiguousName(){
        val duplicated=demoStops.map { it.copy(name="Kumar") }
        assertEquals(unsure,decide("move Kumar tomorrow",duplicated,null))
    }
}
