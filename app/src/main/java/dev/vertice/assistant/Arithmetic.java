package dev.vertice.assistant;

import java.math.*;
import java.util.Locale;

/** Independent bounded arithmetic parser (no script engine, no evaluation of code). */
final class Arithmetic {
    private static final MathContext MC=new MathContext(20,RoundingMode.HALF_UP);
    private final String s;private int p;
    private Arithmetic(String s){this.s=s;}
    static String compute(String in){
        if(in==null||in.length()>150)return null;
        String text=Router.normalize(in).trim();
        // Keep intentional mathematical symbols, normalize only accents and case.
        text=java.text.Normalizer.normalize(in.toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","")
                .replaceFirst("^(?:cuanto (?:es|da)|calcula|calcular|resuelve|resultado de)\\s+","")
                .replaceAll("\\bmas\\b","+").replaceAll("\\bmenos\\b","-").replaceAll("\\b(?:multiplicado por|por)\\b","*")
                .replaceAll("\\b(?:dividido entre|entre)\\b","/").replace("×","*").replace("÷","/").replace(',','.')
                .replaceAll("[¿?¡!\\s]","");
        if(!text.matches("[0-9.+*/()%-]{1,120}")||!text.matches(".*[0-9].*")||text.contains("**")||text.contains("//"))return null;
        try{
            Arithmetic parser=new Arithmetic(text);
            BigDecimal out=parser.expression(0);
            if(parser.p!=text.length())return null;
            return out.stripTrailingZeros().toPlainString();
        }catch(ArithmeticException|IllegalArgumentException e){return null;}
    }
    private BigDecimal expression(int depth){
        if(depth>16)throw new IllegalArgumentException();
        BigDecimal x=term(depth+1);
        while(p<s.length()){
            char op=s.charAt(p);
            if(op!='+'&&op!='-')break;
            p++;BigDecimal y=term(depth+1);x=bound(op=='+'?x.add(y,MC):x.subtract(y,MC));
        }
        return x;
    }
    private BigDecimal term(int depth){
        BigDecimal x=factor(depth+1);
        while(p<s.length()){
            char op=s.charAt(p);
            if(op!='*'&&op!='/')break;
            p++;BigDecimal y=factor(depth+1);x=bound(op=='*'?x.multiply(y,MC):x.divide(y,MC));
        }
        return x;
    }
    private BigDecimal factor(int depth){
        if(depth>18||p>=s.length())throw new IllegalArgumentException();
        char c=s.charAt(p);BigDecimal x;
        if(c=='+'||c=='-'){p++;x=factor(depth+1);if(c=='-')x=x.negate();}
        else if(c=='('){p++;x=expression(depth+1);if(p>=s.length()||s.charAt(p++)!=')')throw new IllegalArgumentException();}
        else{
            int start=p;while(p<s.length()&&(Character.isDigit(s.charAt(p))||s.charAt(p)=='.'))p++;
            if(start==p||p-start>30)throw new IllegalArgumentException();x=new BigDecimal(s.substring(start,p),MC);
        }
        if(p<s.length()&&s.charAt(p)=='%'){p++;x=x.movePointLeft(2);}
        return bound(x);
    }
    private static BigDecimal bound(BigDecimal value){
        if(value.abs().compareTo(new BigDecimal("1e40"))>0)throw new IllegalArgumentException();return value;
    }
}
