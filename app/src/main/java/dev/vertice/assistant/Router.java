package dev.vertice.assistant;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

final class Router {
    static String normalize(String s){
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}","")
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").strip().replaceAll(" +"," ");
    }
    static String stripWake(String s){
        if(s==null)return "";
        return s.strip().replaceFirst("(?iu)^(?:(?:oye|hola)\\s+)?v[eé]rt(?:ice|iz|is)(?:[,!:]\\s*|\\s+|$)","").strip();
    }
    // Full recognizer must confirm the address in pre-roll before executing a one-sentence command.
    static String afterWake(String text){
        if(text==null)return null;
        Matcher m=Pattern.compile("(?iu)^\\s*(?:\\[unk\\]\\s+)?(?:(?:oye|hola)\\s+)?v[eé]rt(?:ice|iz|is)(?:[,!:]\\s*|\\s+|$)(.*)$").matcher(text.strip());
        return m.matches()?m.group(1).strip():null;
    }
    static boolean wake(String s){
        String normalized=normalize(s);
        // A leading unknown token may be noise. Require the explicit address phrase in that case.
        // Never accept unknown + bare name or a general sentence.
        return normalized.matches("vertice(?: unk)?|(?:unk )?(?:oye|hola) vertice(?: unk)?");
    }
    private static final Pattern OPEN=Pattern.compile("^(?:(?:por favor|porfa) )?(?:(?:quiero que|quiero|necesito que|necesito|puedes|podrias|me gustaria|ayudame a|me puedes) )?(?:abre(?:me)?|abrir(?:me)?|inicia|iniciar|entra(?:r)? (?:a|en)|lleva(?:me)? a|usar|usa|accede(?:r)? a|utilizar|ponme|me abres) (.+)$");
    private static final Pattern NOTE=Pattern.compile("(?iu)^(?:guarda(?:me)? (?:una )?nota|anota(?:me)?|apunta(?:me)?|toma nota(?: de)?|recuerda que)\\s*:?\\s+(.+)$");
    private static final String QUANTITY="(?:[0-9]{1,5}|un[o]?|una|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|quince|veinte|treinta)";
    private static final Pattern REMIND=Pattern.compile("(?iu)^(?:recu[eé]rdame|av[ií]same|programa(?: un)? recordatorio|pon(?:me)? (?:un )?recordatorio)\\s+(?:(?:en|dentro de)\\s+)?("+QUANTITY+")\\s+(segundos?|minutos?|horas?|d[ií]as?)\\s*[:,]?\\s+(.+)$");
    private static final Set<String> NEGATIONS=Set.of("no","nunca","sin","ni");
    static Plan plan(String raw){
        String input=stripWake(raw).replaceFirst("(?iu)^[¿¡\\s]*y\\s+(?=la |el |mis |los |las |cu[aá]nt[oa]|qu[eé] )","");
        if(input.isEmpty()||input.length()>600)return null;
        // A supported app search is one atomic action, not a free-form model request.
        AppSearch.Query search=AppSearch.parse(input);
        if(search!=null)return new Plan(List.of(new Plan.Step(Plan.Tool.SEARCH_YOUTUBE,search.text(),0)),false);
        if(AppSearch.requested(input))return null;
        // Explicit sequences; a single invalid step prevents partial execution.
        String[] sequence=input.split("(?iu)\\s+(?:y luego|despu[eé]s|adem[aá]s)\\s+");
        if(sequence.length>1){
            if(sequence.length>4)return null;
            List<Plan.Step> steps=new ArrayList<>();
            for(String part:sequence){
                Plan.Step step=single(part);if(step==null)return null;steps.add(step);
            }
            try{return new Plan(steps,false);}catch(IllegalArgumentException ex){return null;}
        }
        Plan.Step only=single(input);
        if(only!=null){try{return new Plan(List.of(only),false);}catch(IllegalArgumentException e){return null;}}
        // Conjunctions are accepted only for fully recognized read-only queries.
        String[] parts=input.split("(?iu)\\s+y\\s+");
        if(parts.length>=2&&parts.length<=4){
            List<Plan.Step> steps=new ArrayList<>();
            for(String part:parts){Plan.Step step=single(part);if(step==null||step.mutation()||step.tool()==Plan.Tool.OPEN_APP||step.tool()==Plan.Tool.SEARCH_YOUTUBE)return null;steps.add(step);}
            try{return new Plan(steps,false);}catch(IllegalArgumentException e){return null;}
        }
        return null;
    }
    private static Plan.Step single(String input){
        String s=normalize(input);
        if(s.isEmpty()||s.matches("^(?:no|nunca|ni|si|como|explica|que significa)\\b.*"))return null;
        Plan.Step device=DeviceCommands.parse(input);if(device!=null)return device;
        String folder=ExtraCommands.createFolder(input);
        if(folder!=null)return FolderRules.valid(folder)?new Plan.Step(Plan.Tool.CREATE_FOLDER,folder,0):null;
        folder=ExtraCommands.removeFolder(input);
        if(folder!=null)return FolderRules.valid(folder)?new Plan.Step(Plan.Tool.REMOVE_FOLDER,folder,0):null;
        if(ExtraCommands.listFolders(input))return step(Plan.Tool.LIST_FOLDERS);
        Matcher m=NOTE.matcher(input);
        if(m.matches()&&m.group(1).length()<=400)return new Plan.Step(Plan.Tool.WRITE_NOTE,m.group(1).strip(),0);
        m=REMIND.matcher(input);
        if(m.matches()){
            long n=quantity(normalize(m.group(1))),seconds=n;
            String unit=normalize(m.group(2));
            if(unit.startsWith("minuto"))seconds*=60;else if(unit.startsWith("hora"))seconds*=3600;else if(unit.startsWith("dia"))seconds*=86400;
            return seconds>=1&&seconds<=2592000&&m.group(3).length()<=400?new Plan.Step(Plan.Tool.REMIND,m.group(3).strip(),seconds):null;
        }
        if(s.matches("(?:(?:dime|muestrame|indicame|consulta|quiero saber) )?(?:la |el )?(?:hora|hora actual|fecha|fecha actual|que hora es|que dia es|que fecha es)"))return step(Plan.Tool.TIME);
        if(s.matches("(?:(?:dime|muestrame|indicame|consulta|quiero saber) )?(?:la |el |mi )?(?:bateria|nivel de (?:la )?bateria|cuanta bateria (?:tengo|queda)|estado de la bateria)"))return step(Plan.Tool.BATTERY);
        if(s.matches("(?:(?:dime|muestrame|lista|enumera|consulta) )?(?:(?:mis|las) )?(?:apps|aplicaciones|apps instaladas|aplicaciones instaladas|que apps tengo|que aplicaciones tengo|que aplicaciones hay|que apps hay)"))return step(Plan.Tool.LIST_APPS);
        if(s.matches("(?:(?:dime|muestrame|revisa|consulta) )?(?:mis |las )?(?:notas|cuantas notas tengo|que anote)"))return step(Plan.Tool.LIST_NOTES);
        if(s.matches("(?:(?:dime|muestrame|revisa|consulta) )?(?:mis |los )?(?:recordatorios|alertas|pendientes|que tengo pendiente|cuantos recordatorios tengo)"))return step(Plan.Tool.LIST_REMINDERS);
        if(input.matches("(?iu).*(?:[0-9].*[+*/%×÷-]|cu[aá]nto (?:es|da)|calcula|resuelve|\u006d[aá]s|menos|dividido entre).*")&&Arithmetic.compute(input)!=null)
            return new Plan.Step(Plan.Tool.CALCULATE,input,0);
        if(input.matches("(?s).*[\\n\\r\"«»;<>].*")||Arrays.stream(s.split(" ")).anyMatch(NEGATIONS::contains))return null;
        String trimmed=s.replaceFirst(" (?:por favor|porfa|ahora|gracias)$","");
        m=OPEN.matcher(trimmed);
        if(!m.matches())return null;
        String app=m.group(1).replaceFirst("^(?:(?:la|el|a la|app|aplicacion|de|mi) )+","").strip();
        if(app.isEmpty()||app.length()>80||app.matches(".*\\b(?:y|luego|despues|antes|tambien|o)\\b.*"))return null;
        return new Plan.Step(Plan.Tool.OPEN_APP,app,0);
    }
    static boolean explicitAppAction(String input){
        String normalized=normalize(stripWake(input));
        return OPEN.matcher(normalized).matches()||AppSearch.requested(input);
    }
    private static Plan.Step step(Plan.Tool t){return new Plan.Step(t,"",0);}
    private static long quantity(String s){
        Map<String,Integer> words=Map.ofEntries(Map.entry("un",1),Map.entry("uno",1),Map.entry("una",1),Map.entry("dos",2),Map.entry("tres",3),Map.entry("cuatro",4),Map.entry("cinco",5),Map.entry("seis",6),Map.entry("siete",7),Map.entry("ocho",8),Map.entry("nueve",9),Map.entry("diez",10),Map.entry("quince",15),Map.entry("veinte",20),Map.entry("treinta",30));
        return words.containsKey(s)?words.get(s):Long.parseLong(s);
    }
    /** The model cannot invent capabilities. Only explicit intent hints permit a proposal. */
    static Set<Plan.Tool> allowedModelTools(String raw){
        String s=normalize(stripWake(raw));
        if(s.isEmpty()||s.length()>450||s.matches("^(?:no |nunca |si |como |explica |que es|ejemplo).*"))return Set.of();
        EnumSet<Plan.Tool> result=EnumSet.noneOf(Plan.Tool.class);
        if(s.matches(".*\\b(?:hora|fecha)\\b.*"))result.add(Plan.Tool.TIME);
        if(s.matches(".*\\bbateria\\b.*"))result.add(Plan.Tool.BATTERY);
        if(s.matches(".*\\b(?:calcula|calcular|resuelve)\\b.*"))result.add(Plan.Tool.CALCULATE);
        if(s.matches(".*\\b(?:notas|que anote)\\b.*"))result.add(Plan.Tool.LIST_NOTES);
        if(s.matches(".*\\b(?:pendientes|recordatorios|alertas)\\b.*"))result.add(Plan.Tool.LIST_REMINDERS);
        if(s.matches(".*\\b(?:apps|aplicaciones)\\b.*"))result.add(Plan.Tool.LIST_APPS);
        if(s.matches(".*\\bcarpetas\\b.*"))result.add(Plan.Tool.LIST_FOLDERS);
        if(s.matches(".*\\bcarpeta\\b.*")&&s.matches(".*\\b(?:crea|crear|genera|haz|necesito)\\b.*")&&!s.matches(".*\\b(?:no|nunca|sin|ni)\\b.*"))result.add(Plan.Tool.CREATE_FOLDER);
        if(s.matches(".*\\b(?:abre|abrir|abrirme|abreme|usar|iniciar|llevame|inicia|entra|entrar|acceder|ponme)\\b.*")&&!s.matches(".*\\b(?:no|nunca|sin|ni)\\b.*"))result.add(Plan.Tool.OPEN_APP);
        if(s.matches(".*\\b(?:anota|anotame|apunta|apuntame|guardar nota|guarda nota|toma nota)\\b.*"))result.add(Plan.Tool.WRITE_NOTE);
        if(s.matches(".*\\b(?:recuerdame|avisame|recordatorio|se me olvide|hazme recordar)\\b.*"))result.add(Plan.Tool.REMIND);
        if(!s.matches(".*\\b(?:dime|quiero|necesito|puedes|podrias|muestrame|consulta|indicame|revisa|abre|abrir|inicia|entra|calcula|resuelve|guarda|anota|apunta|recuerdame|avisame|recordatorio|olvide|crea|crear|genera|haz|lista)\\b.*"))return Set.of();
        return result;
    }
}
