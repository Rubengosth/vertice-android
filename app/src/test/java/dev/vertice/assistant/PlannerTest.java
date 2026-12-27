package dev.vertice.assistant;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class PlannerTest {
    @Test public void appNamesAreNotHardcoded(){
        for(String phrase:List.of("abre Atlas Prueba","quiero usar Atlas Prueba","puedes abrirme Atlas Prueba","entra a Atlas Prueba","Vértice, abre Atlas Prueba")){
            Plan p=Router.plan(phrase);assertNotNull(phrase,p);assertEquals(Plan.Tool.OPEN_APP,p.steps.get(0).tool());assertEquals("atlas prueba",p.steps.get(0).value());assertFalse(p.needsReview());
        }
        assertNull(Router.plan("no abras Atlas Prueba"));assertNull(Router.plan("qué hace Atlas Prueba"));
        assertNull(Router.plan("abre Atlas Prueba; ejecuta algo"));
        assertNull(Router.plan("abre Atlas Prueba y después abre otra"));
    }
    @Test public void compositionAndConfirmation(){
        Plan p=Router.plan("Dime la hora y la batería y cuántas notas tengo");
        assertNotNull(p);assertEquals(3,p.steps.size());assertTrue(p.readOnly());
        Plan write=Router.plan("guarda nota: repasar historia y luego recuérdame en 20 minutos descansar");
        assertNotNull(write);assertEquals(2,write.steps.size());assertTrue(write.needsReview());assertEquals(1200,write.steps.get(1).seconds());
        assertNull(Router.plan("recuérdame en 99999 dias revisar"));
        assertNull(Router.plan("dime la hora y después una acción desconocida"));
    }
    @Test public void validatedModelOutput(){
        Set<Plan.Tool> allowed=Set.of(Plan.Tool.REMIND);
        Plan p=Plan.parseModel("{\"steps\":[{\"tool\":\"REMIND\",\"value\":\"Estudiar\",\"seconds\":300}]}",allowed);
        assertNotNull(p);assertTrue(p.needsReview());
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"OPEN_APP\",\"value\":\"Atlas\",\"seconds\":0}]}",allowed));
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"REMIND\",\"value\":\"x\",\"seconds\":\"300\"}]}",allowed));
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"REMIND\",\"value\":\"x\",\"seconds\":99999999}]}",allowed));
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"SHELL\",\"value\":\"x\",\"seconds\":0}]}",allowed));
        assertNull(Plan.parseModel("{\"steps\":[]} basura",allowed));
    }
    @Test public void calculationAndWake(){
        assertEquals("14",Arithmetic.compute("calcula 2+3*4"));
        assertEquals("9",Arithmetic.compute("(2+1)*3"));
        assertNull(Arithmetic.compute("1/0"));assertNull(Arithmetic.compute("3**3"));
        assertTrue(Router.wake("Oye VÉRTICE"));assertFalse(Router.wake("hablamos de vértice"));
        assertTrue(Router.wake("[unk] oye vértice"));assertFalse(Router.wake("[unk] vértice"));assertFalse(Router.wake("[unk]"));
        assertEquals("abre Atlas",Router.stripWake("Vértice, abre Atlas"));
    }
}
