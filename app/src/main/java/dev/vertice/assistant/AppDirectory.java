package dev.vertice.assistant;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import java.util.*;

/** Enumerates launchable activities in the current profile, never bypasses Android restrictions. */
final class AppDirectory {
    record Item(String label,ComponentName component){}
    static List<Item> scan(Context context){
        PackageManager pm=context.getPackageManager();
        List<Item> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo info:pm.queryIntentActivities(query,0)){
            ActivityInfo a=info.activityInfo;
            if(a==null||a.applicationInfo==null||!a.exported||!a.enabled||!a.applicationInfo.enabled||(a.applicationInfo.flags&ApplicationInfo.FLAG_SUSPENDED)!=0||a.packageName.equals(context.getPackageName()))continue;
            ComponentName component=new ComponentName(a.packageName,a.name);
            String label=info.loadLabel(pm).toString().strip();
            if(!label.isEmpty()&&label.length()<=80&&seen.add(component.flattenToString()))out.add(new Item(label,component));
        }
        out.sort(Comparator.comparing(item->Router.normalize(item.label())));
        return out;
    }
    static List<Item> match(String label,List<Item> items){
        String q=Router.normalize(label).replace(" ","");
        List<Item> out=new ArrayList<>();
        if(q.isEmpty())return out;
        for(Item item:items)if(Router.normalize(item.label()).replace(" ","").equals(q))out.add(item);
        return out;
    }
    static List<Item> suggestions(String label,List<Item> items){
        List<String> candidates=NameMatcher.suggest(label,items.stream().map(Item::label).collect(java.util.stream.Collectors.toList()));
        List<Item> out=new ArrayList<>();
        for(String name:candidates)for(Item item:items)if(item.label().equals(name)&&!out.contains(item))out.add(item);
        return out.subList(0,Math.min(5,out.size()));
    }
    static boolean userNamed(String utterance,String label){
        String l=Router.normalize(label);
        return l.length()>=2&&NameMatcher.mentioned(utterance,label);
    }
    static boolean launch(Activity activity,Item item){
        // Validate the exact component is still available before launch.
        for(Item current:scan(activity))if(current.component().equals(item.component())){
            try{activity.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(current.component()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}
            catch(RuntimeException ignored){return false;}
        }
        return false;
    }
}
