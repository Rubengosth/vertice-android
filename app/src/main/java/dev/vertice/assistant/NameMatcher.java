package dev.vertice.assistant;

import java.util.*;

/** Local catalog matching. A near match is only a suggestion, never an automatic launch. */
final class NameMatcher {
    private static String key(String s){return Router.normalize(s).replace(" ","");}
    static boolean mentioned(String utterance,String label){
        String normalized=Router.normalize(utterance),target=Router.normalize(label);
        if(target.length()<2)return false;
        String[] words=normalized.split(" ");
        for(int start=0;start<words.length;start++){
            StringBuilder candidate=new StringBuilder();
            for(int end=start;end<Math.min(words.length,start+8);end++){
                candidate.append(words[end]);
                if(candidate.toString().equals(key(target)))return true;
                if(candidate.length()>key(target).length())break;
            }
        }
        return false;
    }
    static List<String> suggest(String requested,List<String> labels){
        String query=key(requested);if(query.length()<3||query.length()>80)return List.of();
        Map<String,Integer> scored=new HashMap<>();
        for(String label:labels){
            String target=key(label);if(target.length()<3)continue;
            int distance=distance(query,target);
            int tolerance=query.length()>=8?2:1;
            if(target.equals(query))scored.put(label,0);
            else if(distance<=tolerance)scored.put(label,10+distance);
            else if(target.startsWith(query)&&query.length()>=4)scored.put(label,30+Math.min(20,target.length()-query.length()));
        }
        return scored.keySet().stream().sorted(Comparator.comparingInt((String s)->scored.get(s)).thenComparing(String::compareToIgnoreCase)).limit(5).collect(java.util.stream.Collectors.toList());
    }
    private static int distance(String a,String b){
        int[] prev=new int[b.length()+1];
        for(int j=0;j<=b.length();j++)prev[j]=j;
        for(int i=1;i<=a.length();i++){
            int[] next=new int[b.length()+1];next[0]=i;
            for(int j=1;j<=b.length();j++)next[j]=Math.min(Math.min(prev[j]+1,next[j-1]+1),prev[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
            prev=next;
        }
        return prev[b.length()];
    }
}
