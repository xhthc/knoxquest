package io.github.xhthc.knoxquest.editor;

import java.math.BigDecimal;
import java.util.*;

/** Stable pack diffs: LF, two spaces, lexical object keys and authored array order. */
public final class MiniJsonWriter {
    private MiniJsonWriter() {}
    public static String write(Object value) {
        var out=new StringBuilder();
        append(out,value,0,true);
        return out.append('\n').toString();
    }

    static String compact(Object value) {
        var out=new StringBuilder();
        append(out,value,0,false);
        return out.toString();
    }

    private static void append(StringBuilder out,Object value,int depth,boolean pretty) {
        if (value==null || value instanceof Boolean) out.append(value);
        else if (value instanceof Number n) out.append(new BigDecimal(n.toString()).stripTrailingZeros().toPlainString());
        else if (value instanceof String text) {
            out.append('"');
            for (int i=0;i<text.length();i++) {
                char c=text.charAt(i);
                switch (c) {
                    case '"','\\' -> out.append('\\').append(c);
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    default -> { if (c<32) out.append("\\u%04x".formatted((int)c)); else out.append(c); }
                }
            }
            out.append('"');
        } else {
            boolean object=value instanceof Map;
            var items=object ? new TreeMap<>((Map<?,?>)value).entrySet() : (List<?>)value;
            out.append(object?'{':'[');
            int i=0;
            for (Object item:items) {
                if (i++>0) out.append(',');
                if (pretty) out.append('\n').append("  ".repeat(depth+1));
                if (item instanceof Map.Entry<?,?> entry) {
                    append(out,(String)entry.getKey(),depth+1,pretty);
                    out.append(pretty?": ":":"); item=entry.getValue();
                }
                append(out,item,depth+1,pretty);
            }
            if (pretty && i>0) out.append('\n').append("  ".repeat(depth));
            out.append(object?'}':']');
        }
    }
}
