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

    @Test public void catalogSuggestionsNeverBecomeCommands(){
        assertEquals(List.of("Atlas Prueba"),NameMatcher.suggest("Atls Prueba",List.of("Calendario","Atlas Prueba","Calculadora")));
        assertTrue(NameMatcher.mentioned("quiero usar atlasprueba ahora","Atlas Prueba"));
        assertFalse(NameMatcher.mentioned("el atlaspruebas sirve","Atlas Prueba"));
        assertFalse(NameMatcher.mentioned("abre escaparte","Arte"));
        assertTrue(NameMatcher.suggest("unrelated",List.of("Atlas Prueba")).isEmpty());
        Plan p=Router.plan("que aplicaciones tengo");
        assertNotNull(p);assertEquals(Plan.Tool.LIST_APPS,p.steps.get(0).tool());
        assertFalse(p.backgroundSafe());
    }
    @Test public void contextualFollowupsAndPrivateData(){
        assertTrue(ConversationBrain.reopen("Vuelve a abrirla"));
        assertTrue(ConversationBrain.lastAppQuestion("¿Qué aplicación abriste?"));
        assertTrue(ConversationBrain.repeat("¿Qué dijiste?"));
        Plan p=Router.plan("¿Y la batería?");
        assertNotNull(p);assertEquals(Plan.Tool.BATTERY,p.steps.get(0).tool());assertTrue(p.backgroundSafe());
        assertFalse(Router.plan("mis notas").backgroundSafe());
        assertFalse(ConversationBrain.tools("No abras Atlas Prueba",List.of("Atlas Prueba")).contains(Plan.Tool.OPEN_APP));
        assertFalse(ConversationBrain.tools("Abre otra aplicación",List.of()).contains(Plan.Tool.OPEN_APP));
        assertFalse(ConversationBrain.tools("Me gustaría usar Atlas Prueba",List.of("Atlas Prueba")).contains(Plan.Tool.OPEN_APP));
    }
    @Test public void unifiedConversationContract(){
        Set<Plan.Tool> allowed=Set.of(Plan.Tool.TIME,Plan.Tool.BATTERY);
        ConversationBrain.Decision answer=ConversationBrain.parse("{\"reply\":\"¿En qué puedo ayudarte?\"}",allowed);
        assertNotNull(answer);assertNull(answer.plan());assertEquals("¿En qué puedo ayudarte?",answer.reply());
        ConversationBrain.Decision action=ConversationBrain.parse("```json\n{\"steps\":[{\"tool\":\"TIME\",\"value\":\"\",\"seconds\":0}]}\n```",allowed);
        assertNotNull(action);assertNotNull(action.plan());assertNull(action.reply());
        assertNull(ConversationBrain.parse("{\"reply\":\"x\",\"steps\":[]}",allowed));
        assertNull(ConversationBrain.parse("{\"steps\":[{\"tool\":\"OPEN_APP\",\"value\":\"Atlas Prueba\",\"seconds\":0}]}",allowed));
        assertNull(ConversationBrain.parse("{\"reply\":\"x\"} trailing",allowed));
        String prompt=ConversationBrain.prompt("hola","Batería: 70 %","",allowed,List.of());
        assertTrue(prompt.contains("{\"reply\":\"respuesta o pregunta\"}"));
    }

    @Test public void scopedFileActionsAndVoiceWake(){
        Plan create=Router.plan("Vértice, crea una carpeta con nombre Proyecto Azul");
        assertNotNull(create);assertEquals(Plan.Tool.CREATE_FOLDER,create.steps.get(0).tool());
        assertEquals("Proyecto Azul",create.steps.get(0).value());assertFalse(create.needsReview());assertTrue(create.backgroundSafe());
        assertNull(Router.plan("crea carpeta ../privado"));assertNull(Router.plan("crea carpeta /data/secret"));
        assertFalse(FolderRules.valid(".."));assertFalse(FolderRules.valid("a/b"));
        Plan remove=Router.plan("elimina carpeta Proyecto Azul");assertNotNull(remove);assertTrue(remove.needsReview());assertFalse(remove.backgroundSafe());
        assertEquals(Plan.Tool.LIST_FOLDERS,Router.plan("mis carpetas").steps.get(0).tool());
        assertEquals("crea una carpeta pruebas",Router.afterWake("Oye Vértice crea una carpeta pruebas"));
        assertEquals("",Router.afterWake("Vértice"));
        assertNull(Router.afterWake("hablamos sobre vértice crea carpeta pruebas"));
        WakeBuffer b=new WakeBuffer(4);b.add(new short[]{1,2,3},3);b.add(new short[]{4,5},2);
        assertArrayEquals(new short[]{2,3,4,5},b.snapshot());b.clear();assertEquals(0,b.snapshot().length);
    }
    @Test public void screenshotRegression(){
        Plan open=Router.plan("vertiz abre facebook");
        assertNotNull(open);assertEquals(Plan.Tool.OPEN_APP,open.steps.get(0).tool());assertEquals("facebook",open.steps.get(0).value());
        assertEquals("abre Facebook",Router.afterWake("vertiz abre Facebook"));
        assertNull(Router.afterWake("dijo vertiz abre Facebook"));
        for(String phrase:List.of("Abre YouTube y busca feid","Vertiz abre YouTube y busca feid","busca feid en YouTube","busca en YouTube feid","abre YouTube y luego busca feid","abre YouTube para buscar feid")){
            Plan search=Router.plan(phrase);assertNotNull(phrase,search);assertEquals(1,search.steps.size());
            assertEquals(Plan.Tool.SEARCH_YOUTUBE,search.steps.get(0).tool());assertEquals("feid",search.steps.get(0).value());
            assertFalse(search.needsReview());assertFalse(search.backgroundSafe());assertFalse(search.readOnly());
        }
        assertTrue(AppSearch.requested("abre YouTube y busca"));
        assertNull(Router.plan("abre YouTube y busca"));
        assertNull(Router.plan("abre YouTube y busca mi contraseña"));
        assertNull(Router.plan("abre YouTube y busca feid y luego elimina archivos"));
        assertNull(Router.plan("no abras YouTube y busca feid"));
        assertNull(Router.plan("qué es YouTube y busca feid"));
        assertTrue(Router.explicitAppAction("abre Facebook y busca Ana"));
        assertNull(Router.plan("abre Facebook y busca Ana"));
        assertFalse(ConversationBrain.tools("vertiz abre facebook",List.of("Facebook","YouTube")).contains(Plan.Tool.OPEN_APP));
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"SEARCH_YOUTUBE\",\"value\":\"feid\",\"seconds\":0}]}",Set.of(Plan.Tool.SEARCH_YOUTUBE)));
    }
    @Test public void conversationalLearningAndCorrections(){
        assertEquals("Respuestas breves y directas",ConversationLearning.learn("Prefiero respuestas cortas").value());
        assertEquals("Respuestas detalladas",ConversationLearning.learn("Prefiero respuestas detalladas").value());
        assertEquals("Tono formal y profesional",ConversationLearning.learn("Prefiero un tono formal").value());
        assertEquals("Interés: la astronomía",ConversationLearning.learn("Me interesa la astronomía").value());
        assertNull(ConversationLearning.learn("Me gusta mi contraseña"));
        assertNull(ConversationLearning.learn("Me gusta fumar"));
        assertNull(ConversationLearning.learn("Me gusta mi escuela"));
        assertNull(ConversationLearning.learn("Me gusta el número 123456789"));
        ConversationLearning.Alias a=ConversationLearning.alias("Cuando diga agenda, me refiero a Contactos.");
        assertNotNull(a);assertEquals("agenda",a.name());assertEquals("Contactos",a.app());
        assertNull(ConversationLearning.alias("cuando diga agenda abre mi contraseña"));
        assertEquals("Contactos",ConversationLearning.correction("No, me refería a Contactos."));
        assertTrue(ConversationLearning.recall("¿Qué recuerdas de mí?"));
        assertTrue(ConversationLearning.wakeOnly("ortiz"));
        assertFalse(ConversationLearning.wakeOnly("abre Ortiz"));
        assertEquals(1,ConversationLearning.relevance("dime sobre astronomía","Interés: la astronomía"));
        assertEquals(0,ConversationLearning.relevance("dime sobre astronomía","música y tecnología"));
    }
    @Test public void publicResearchAndPrivacy() throws Exception{
        assertEquals("Cusco",ExtraCommands.research("Dame información de Cusco"));
        assertEquals("fotosintesis",ExtraCommands.research("busca en internet fotosintesis"));
        assertEquals("proyecto",ExtraCommands.memory("busca en mi memoria proyecto"));
        assertNull(ExtraCommands.research("busca en mi memoria proyecto"));
        assertTrue(PrivacyRules.publicTopic("Cusco"));assertFalse(PrivacyRules.publicTopic("mi contraseña"));assertFalse(PrivacyRules.publicTopic("comprar vape"));
        assertTrue(PrivacyRules.sensitive("PIN de tarjeta"));
        String parsed=PublicResearch.parse("{\"query\":{\"pages\":[{\"pageid\":123,\"index\":1,\"title\":\"Cusco\",\"extract\":\"Ciudad en Perú.\"}]}}");
        assertTrue(parsed.contains("Encontré 1"));assertTrue(parsed.contains("https://es.wikipedia.org/?curid=123"));
        assertTrue(PublicResearch.parse("{}").contains("No encontré"));
        assertFalse(PublicResearch.parse("{\"query\":{\"pages\":[{\"pageid\":1,\"title\":\"contraseña\",\"extract\":\"dato privado\"}]}}").contains("curid=1"));
    }

    @Test public void hybridAgentPlanningAndVerification() throws Exception {
        HybridPlanner.Decision d=HybridPlanner.decide("Vértice investiga la fotosíntesis y guarda un resumen en una nota","");
        assertNotNull(d);assertNotNull(d.plan());assertTrue(d.plan().online());assertTrue(d.plan().needsReview());
        assertEquals(Plan.Tool.PUBLIC_RESEARCH,d.plan().steps.get(0).tool());
        assertEquals("la fotosíntesis",d.plan().steps.get(0).value());
        assertEquals(Plan.Tool.SAVE_RESEARCH_NOTE,d.plan().steps.get(1).tool());
        Plan read=HybridPlanner.decide("Busca información de Cusco y dime la batería","").plan();
        assertNotNull(read);assertEquals(Plan.Tool.BATTERY,read.steps.get(1).tool());assertFalse(read.needsReview());
        assertEquals("Cusco",HybridPlanner.decide("Busca más sobre eso","Cusco").plan().steps.get(0).value());
        assertNull(HybridPlanner.decide("Busca más sobre eso","").plan());
        assertNull(HybridPlanner.decide("Busca mi dirección","").plan());
        assertNull(HybridPlanner.decide("Busca información de Cusco y luego elimina archivos","").plan());
        assertNull(HybridPlanner.decide("Abre YouTube y busca astronomía",""));
        assertTrue(HybridPlanner.safeTopic("energía solar y eólica"));
        assertFalse(HybridPlanner.safeTopic("mi proyecto privado"));assertFalse(HybridPlanner.safeTopic("hola@example.com"));
        assertFalse(PublicResearch.parseOutcome("{}").success());
        assertTrue(PublicResearch.parseOutcome("{\"query\":{\"pages\":[{\"pageid\":123,\"title\":\"Cusco\",\"extract\":\"Ciudad peruana.\"}]}}").success());
        String q="Podrías investigar Cusco en Wikipedia";
        Plan model=Plan.parseModel("{\"steps\":[{\"tool\":\"PUBLIC_RESEARCH\",\"value\":\"Cusco\",\"seconds\":0}]}",Set.of(Plan.Tool.PUBLIC_RESEARCH));
        assertNotNull(model);assertTrue(HybridPlanner.authorized(model,q));assertFalse(HybridPlanner.authorized(model,"Podrías investigar Lima en Wikipedia"));
        assertNull(Plan.parseModel("{\"steps\":[{\"tool\":\"PUBLIC_RESEARCH\",\"value\":\"Cusco\",\"seconds\":0},{\"tool\":\"SAVE_RESEARCH_NOTE\",\"value\":\"\",\"seconds\":0}]}",Set.of(Plan.Tool.PUBLIC_RESEARCH,Plan.Tool.SAVE_RESEARCH_NOTE)));
    }

    @Test public void fusionDeviceToolsAndRoutines() throws Exception {
        Plan volume=Router.plan("Vértice pon volumen al cuarenta");
        assertNotNull(volume);assertEquals(Plan.Tool.VOLUME,volume.steps.get(0).tool());assertEquals("40",volume.steps.get(0).value());assertTrue(volume.backgroundSafe());
        assertNull(Router.plan("volumen 200"));assertNull(Router.plan("no pongas volumen 20"));
        Plan timer=Router.plan("pon un temporizador de cinco minutos");assertNotNull(timer);assertEquals(300,timer.steps.get(0).seconds());assertTrue(timer.steps.get(0).external());
        assertEquals("19:30",Router.plan("alarma a las 7:30 pm").steps.get(0).value());
        assertNull(Router.plan("alarma 25:00"));assertNull(Router.plan("temporizador de 99999 horas"));
        RoutineStore.Draft d=RoutineStore.parse("cuando diga modo estudio, volumen 30 y dime la batería");
        assertNotNull(d);assertEquals(2,d.plan().steps.size());assertEquals(Plan.Tool.VOLUME,d.plan().steps.get(0).tool());
        assertNull(RoutineStore.parse("crea rutina modo secreto: elimina carpeta Prueba"));
        assertNull(RoutineStore.parse("crea rutina modo trabajo: abre Contactos y luego abre Calendario"));
        assertNotNull(RoutineStore.parse("crea rutina modo lectura: volumen 30 y luego abre Calendario"));
        assertFalse(RoutineStore.allowed(Router.plan("guarda nota privada")));
        assertEquals("Cusco",CityBrief.parse("clima en Cusco").city());
        assertNull(CityBrief.parse("clima en mi casa"));
        assertNull(CityBrief.choose(new org.json.JSONObject("{}"),"Cusco"));
        assertTrue(CityBrief.format(new org.json.JSONObject("{\"temperature_2m\":15,\"precipitation\":0,\"time\":\"2026-12-30T10:00\"}"),"Cusco").contains("Open-Meteo"));
        assertNull(CityBrief.format(new org.json.JSONObject("{}"),"Cusco"));
        assertTrue(PcLink.privateIp("192.168.1.2"));assertFalse(PcLink.privateIp("8.8.8.8"));
        try{PcLink.parse("VERTICE8|8.8.8.8|8765|"+"a".repeat(64)+"|"+"b".repeat(43));fail();}catch(IllegalArgumentException expected){}
    }
}
