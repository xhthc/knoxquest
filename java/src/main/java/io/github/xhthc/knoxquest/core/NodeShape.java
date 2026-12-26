package io.github.xhthc.knoxquest.core;

import java.util.*;
import static java.lang.Math.*;

/** Shared unit outlines for drawing and ray/segment intersections. */
public final class NodeShape {
    public record Point(float x,float y) {}
    private static final Map<String,List<Point>> paths=new HashMap<>();
    static {
        for (String shape:QuestModel.SHAPES) {
            int sides=switch (shape) {
                case "diamond" -> 4; case "pentagon" -> 5; case "hexagon" -> 6;
                case "octagon" -> 8; case "heart" -> 48; case "gear" -> 36; default -> 0;
            };
            var points=new ArrayList<Point>();
            for (int i=0;i<sides;i++) {
                double a=2*PI*i/sides, r=shape.equals("gear") && i%4>=2 ? .81:1;
                if (shape.equals("heart")) points.add(new Point((float)(.38*sin(a)+.62*pow(sin(a),3)),
                        (float)(-13*cos(a)+5*cos(2*a)+2*cos(3*a)+cos(4*a)-2)/16));
                else points.add(new Point((float)(r*sin(a)),(float)(-r*cos(a))));
            }
            paths.put(shape,List.copyOf(points));
        }
    }
    public static List<Point> path(String shape) { return paths.get(shape); }
    public static float rim(String shape,float dx,float dy,float radius) {
        if (shape.equals("circle")) return 1;
        var path=path(shape);
        if (path.isEmpty()) {
            float corner=shape.equals("rsquare") ? 1/radius:0, x=abs(dx),y=abs(dy);
            float extent=shape.equals("none")?.65f:1;
            if (min(x,y)<=max(x,y)*(1-corner)) return extent/max(x,y);
            float c=1-corner;
            return extent*(c*(x+y)+(float)sqrt(max(0,corner*corner-c*c*(x-y)*(x-y))));
        }
        var a=path.getLast();
        for (var b:path) {
            float ax=a.x*dy-a.y*dx, bx=b.x*dy-b.y*dx;
            if ((ax>=0 && bx<=0 || ax<=0 && bx>=0) && ax!=bx) {
                float t=(a.x*b.y-a.y*b.x)/(ax-bx);
                if (t>0) return t;
            }
            a=b;
        }
        return 1;
    }
}
