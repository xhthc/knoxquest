package io.github.xhthc.knoxquest.core;

import java.util.*;
import java.util.regex.Pattern;

public final class Markup {
    public record Span(String text, boolean bold, int color, String quest) {}
    private static final Pattern TOKEN=Pattern.compile("\\*\\*|\\{#[a-fA-F0-9]{6}}|\\{}|\\[\\[quest:([a-z0-9_]+)\\|([^]\\r\\n]+)]]|\\n");

    public static List<Span> parse(String text) {
        var spans=new ArrayList<Span>();
        var m=TOKEN.matcher(text);
        int start=0, color=0;
        boolean bold=false;
        while (m.find()) {
            if (m.start()>start) spans.add(new Span(text.substring(start,m.start()),bold,color,null));
            switch (m.group()) {
                case "**" -> bold=!bold;
                case "{}" -> color=0;
                case "\n" -> spans.add(new Span("\n",bold,color,null));
                default -> {
                    if (m.group(1)!=null) spans.add(new Span(m.group(2),bold,color,m.group(1)));
                    else color=QuestModel.parseHexAbgr(m.group().substring(1,8),0);
                }
            }
            start=m.end();
        }
        if (start<text.length()) spans.add(new Span(text.substring(start),bold,color,null));
        return List.copyOf(spans);
    }
}
