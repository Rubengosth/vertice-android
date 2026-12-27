package dev.vertice.assistant;

import java.util.regex.Pattern;

/** Only one display name. Never interpret user text as an absolute or relative path. */
final class FolderRules {
    private static final Pattern NAME=Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M} _.-]{0,63}");
    static boolean valid(String name){
        return name!=null&&name.equals(name.strip())&&NAME.matcher(name).matches()&&!name.contains("..")&&!name.endsWith(".");
    }
}
