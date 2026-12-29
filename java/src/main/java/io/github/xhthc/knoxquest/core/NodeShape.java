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
    /** Half-side of the centered square that clears the diagonals (or the heart's notch). */
    public static float iconSize(String shape,float radius,float scale,float stroke) {
        float limit=switch (shape) {
            case "none" -> 1;
            case "square", "rsquare" -> .98f;
            case "diamond" -> .5f;
            case "pentagon" -> .579f;
            case "hexagon" -> .633f;
            case "heart" -> .4375f;
            case "gear" -> .56f;
            default -> .707f;
        };
        return 2*min(radius*scale,shape.equals("none")?radius:max(1,radius*limit-stroke/2-1));
    }
    public static float cornerX(String shape,float radius,boolean optional) {
        // Keep the 14 px backing outside the 5 px selection rim, even when zoomed out.
        float gap=switch (shape) {
            case "square", "rsquare", "heart" -> 13;
            default -> clamp(17-radius*.3f,10f,13f);
        };
        float x=radius+gap;
        if (!optional) return x;
        // Keep the nearest corner outside the dotted ring, including its antialiasing fringe.
        float outer=radius+12, y=radius-7;
        return max(x,7+(float)sqrt(outer*outer-y*y));
    }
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
