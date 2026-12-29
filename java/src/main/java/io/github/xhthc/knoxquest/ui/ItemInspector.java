package io.github.xhthc.knoxquest.ui;

import imgui.ImFont;
import io.github.xhthc.knoxquest.core.ItemInspection;
import io.github.xhthc.knoxquest.core.ItemInspection.Page;
import io.github.xhthc.knoxquest.core.Markup;
import io.github.xhthc.knoxquest.core.QuestModel.*;
import io.github.xhthc.knoxquest.runtime.ItemLookup;
import io.github.xhthc.knoxquest.runtime.RecipeIndex.*;
import java.util.*;
import static java.lang.Math.*;

/** Render-thread item navigation. Only the top layer receives pointer and keyboard input. */
final class ItemInspector {
    private final FieldAtlas a;
    final ItemInspection nav=new ItemInspection();
    private RewardSpec table;
    private float tableScroll;
    private List<RecipeInfo> usesSource=List.of(), filteredUses=List.of();
    private String usesQuery="";
    record Hover(String id,int count,String rule,String hint,String extra,boolean choice) {
        String identity() { return id+"\n"+count+"\n"+rule+"\n"+hint+"\n"+extra; }
    }
    Hover hover;
    ItemInspector(FieldAtlas atlas) { a=atlas; }
    private String ui(String key) { return a.ui(key); }
    boolean modal() { return nav.page()!=null || table!=null; }
    boolean typing() { return nav.page()!=null && nav.page().searching; }
    void blur() { if (nav.page()!=null) nav.page().searching=false; }
    void type(int cp) {
        var page=nav.page();
        if (typing() && page.query.length()<60) page.filter(page.query+Character.toString(cp));
    }
    void backspace() {
        var p=nav.page();
        if (!typing()) nav.back();
        else if (!p.query.isEmpty()) p.filter(p.query.substring(0,p.query.offsetByCodePoints(p.query.length(),-1)));
    }
    void reset() { nav.escape(); table=null; hover=null; usesSource=filteredUses=List.of(); usesQuery=""; }
    boolean escape() {
        if (nav.escape()) return true;
        if (table==null) return false;
        table=null; return true;
    }
    void openTable(RewardSpec r) { table=r; tableScroll=0; hover=null; KnoxQuestOverlay.discardClicks(); }
    void note(String title,String hint) { slot("",1,title,hint,"",false); }
    void slot(String id,int count,String rule,String hint,String extra,boolean choice) {
        hover=new Hover(id,count,rule,hint,extra,choice);
    }
    void reward(RewardSpec reward,RewardSpec parent) {
        String hint=a.optional(reward.hintKey());
        if (parent!=null && !parent.hintKey().isEmpty()) hint=a.optional(parent.hintKey())+(hint.isEmpty()?"":"\n"+hint);
        String team=(parent==null?reward:parent).teamReward()?ui("TeamReward"):"";
        if (reward.type()==RewardType.ITEM) {
            slot((String)reward.params().get("item"),reward.count(),team,hint,withFluid(reward,a.optional(reward.labelKey())),parent!=null && parent.type()==RewardType.CHOICE);
        } else if (!hint.isEmpty() || table!=null) note(a.itemName(reward)+(team.isEmpty()?"":"\n"+team),hint);
    }

    String withFluid(RewardSpec reward,String label) {
        if (!(reward.params().get("fluid") instanceof String id)) return label;
        String volume=reward.params().get("fluidAmount") instanceof Number n ? amount(n.floatValue(),0,true) : ui("FullCapacity");
        return (label.isBlank()?"":label+"  ·  ")+ItemLookup.current.name("FLUID",id)+"  "+volume;
    }

    private String location(LootSpotInfo spot) { return ItemInspection.location(spot,key->a.optional("IGUI_KnoxQuest_Place_"+key)); }
    private String number(float n) {
        String s=n==(int)n?Integer.toString((int)n):Float.toString(n);
        return "RU".equals(a.language)?s.replace('.',','):s;
    }
    private String amount(float count,float max,boolean fluid) {
        if (!fluid && count==1 && max<=1) return "";
        String value=number(count)+(max>count?"–"+number(max):"");
        return fluid?value+" "+ui("Litre"):"×"+value;
    }
    private String amount(Quantity q,boolean fluid) {
        if (!q.partial()) return amount(q.count(),q.max(),fluid);
        return number(q.count())+(q.max()>q.count()?"–"+number(q.max()):"")+" "+ui(q.count()==1 && q.max()<=1?"UseUnit":"UsesUnit");
    }
    private String liquid(FluidInfo fluid,boolean created) {
        return (created?ui("Fill")+": ":"")+fluid.label()+"  "+amount(fluid.count(),fluid.max(),true)
                +("Mixture".equals(fluid.mode())?" ("+ui("Mixture")+")":"");
    }
    private String resource(List<String> items,String label) {
        if (items.isEmpty()) return Objects.toString(label,"");
        String name=a.textures.name(items.getFirst());
        return name+(items.size()>1?" (+"+(items.size()-1)+")":"");
    }
    private String requirements(RecipeInfo recipe) {
        var list=new StringJoiner("  ·  ");
        for (var skill:recipe.skills()) list.add(skill.name()+" "+skill.level());
        if (recipe.surface()) list.add(ui("Surface"));
        if (!recipe.workstation().isBlank()) list.add(ui("Workstation")+(recipe.workstation().equals("*")?"":": "+recipe.workstation()));
        if (recipe.learn()) list.add(ui("LearnRecipe"));
        return list.toString();
    }

    private record Line(ImFont font,int color,String text,List<Markup.Span> markup) {}
    private void line(List<Line> lines,ImFont face,int color,String text) { lines.add(new Line(face,color,text,null)); }
    private void divider(List<Line> lines) { lines.add(new Line(null,0,"",null)); }
    void preview(boolean visible) {
        var h=hover;
        boolean item=!h.id.isEmpty();
        var lookup=ItemLookup.current;
        List<LootSpotInfo> spots=item && a.inGame?lookup.spots(h.id):List.of();
        if (item) {
            lookup.requestRecipes();
            if (ItemInspection.activate(h.choice,a.click,a.context,a.inspectKey!=0,a.typing())) {
                nav.open(h.id,h.hint,a.inspectKey=='U'?1:-1);
                a.click=a.context=false; KnoxQuestOverlay.discardClicks(); return;
            }
        }
        if (!visible) return;
        var lines=new ArrayList<Line>();
        if (item) {
            line(lines,a.bold,a.ink,a.textures.name(h.id)+(h.count>1?"  ×"+h.count:""));
            if (a.details()) line(lines,a.label,a.muted,h.id+(h.rule.isBlank()?"":"   ·   "+h.rule));
            else if (!h.rule.isBlank()) line(lines,a.label,a.muted,h.rule);
        } else line(lines,a.font,a.ink,h.rule);
        if (!h.extra.isBlank()) line(lines,a.label,a.sub,h.extra);
        if (!h.hint.isBlank()) {
            divider(lines); lines.add(new Line(a.font,a.sub,"",Markup.parse(h.hint)));
        }
        if (item) {
            divider(lines);
            var index=lookup.index();
            List<RecipeInfo> recipes=index==null?List.of():index.recipes(h.id);
            if (!a.inGame) line(lines,a.font,a.sub,ui("LoadWorldLoot"));
            else {
                String places=ItemInspection.previewPlaces(!recipes.isEmpty(),spots,this::location,ui("Place_Unknown"));
                String source=places.isEmpty()?ui(lookup.loaded(h.id)?"NoSpawns":"LoadingItems"):places;
                line(lines,a.font,a.ink,ui("FindItem")+": "+source);
            }
            if (!recipes.isEmpty()) {
                divider(lines);
                var recipe=recipes.getFirst();
                line(lines,a.bold,a.ink,ui("QuickCraft")+": "+recipe.name()+(recipes.size()>1?"  (1 "+ui("Of")+" "+recipes.size()+")":""));
                int n=0;
                for (var in:recipe.inputs()) {
                    if (++n>5) break;
                    String quantity=amount(in.amount(in.items().isEmpty()?null:in.items().getFirst()),in.fluid());
                    String text=in.conditional()?ui("ConditionalInput"):resource(in.items(),in.label());
                    line(lines,a.label,a.sub,text+(quantity.isEmpty()?"":"  "+quantity)+(in.keep()?" ("+ui("Tool")+")":""));
                    if (in.consumed()!=null) line(lines,a.label,a.sub,liquid(in.consumed(),false));
                    if (in.created()!=null) line(lines,a.label,a.sub,liquid(in.created(),true));
                }
                for (var output:recipe.outputs()) {
                    if (output.items().contains(h.id) && output.count()>1)
                        line(lines,a.label,a.sub,ui("Result")+": "+a.textures.name(h.id)+"  "+amount(output.count(),output.max(),false));
                    if (output.created()!=null) line(lines,a.label,a.sub,liquid(output.created(),true));
                }
                String needs=requirements(recipe);
                if (!needs.isEmpty()) line(lines,a.label,a.muted,needs);
            }
            divider(lines); line(lines,a.label,a.brass,ui(a.editor!=null && !modal()?"InspectEditor":h.choice?"InspectChoice":"InspectItem"));
        }
        float width=min(392,a.w-16),full=layout(lines,0,0,width,false)+22,height=min(full,a.h-16);
        float x=ItemInspection.anchor(a.mx,width,a.w),y=ItemInspection.anchor(a.my,height,a.h);
        a.tipLimit=full-height; a.tipScroll=min(a.tipScroll,a.tipLimit);
        a.box(x,y,width,height,a.card,a.rim);
        a.d.pushClipRect(x,y+9,x+width,y+height-9,true);
        layout(lines,x,y+11-a.tipScroll,width,true);
        a.d.popClipRect(); a.scrollbar(x+width-7,y+6,height-12,a.tipScroll,a.tipLimit);
    }
    private float layout(List<Line> lines,float x,float y,float width,boolean draw) {
        float start=y; x+=14; width-=28;
        for (var line:lines) {
            if (line.font==null) {
                if (draw) a.rule(x,y+4,x+width);
                y+=12;
            } else if (line.markup!=null) y+=a.rich(line.markup,x,y,width,false,draw)+4;
            else {
                float size=line.font.getFontSize();
                if (draw) a.d.addText(line.font,size,x,y,line.color,line.text,width);
                y+=line.font.calcTextSizeAY(size,Float.MAX_VALUE,width,line.text)+4;
            }
        }
        return y-start;
    }

    void draw() {
        var p=nav.page();
        float width=min(760,a.w-24),height=min(688,a.h-24),x=round((a.w-width)/2),y=round((a.h-height)/2);
        float end=x+width-22,bottom=y+height-18;
        a.d.addRectFilled(0,0,a.w,a.h,0xb5090605);
        a.box(x,y,width,height,a.panel,a.rim);
        if (a.pressed(!a.hit(x,y,width,height)) || a.button(end-32,y+20,32,32,"×",false,true)) { a.escape(); return; }
        x+=22; width-=44;
        if (p==null) { table(x,y,end,bottom); return; }
        if (nav.canBack()) {
            if (a.button(end-148,y+20,106,32,"   "+ui("Back"),false,true)) { nav.back(); return; }
            float bx=end-134,by=y+36;
            a.d.addLine(bx,by,bx+13,by,a.ink,1.5f); a.d.addLine(bx,by,bx+5,by-5,a.ink,1.5f); a.d.addLine(bx,by,bx+5,by+5,a.ink,1.5f);
        }
        a.box(x,y+15,44,44,a.iconWell,a.rim); a.icon(p.item,x+22,y+37,32,255);
        float titleWidth=width-(nav.canBack()?221:110);
        a.write(a.display,x+58,y+(a.details()?13:24),a.ink,a.shorten(a.display,a.textures.name(p.item),titleWidth));
        if (a.details()) a.small(x+58,y+42,a.muted,a.shorten(a.label,p.item,titleWidth));
        if (a.hit(x,y+15,44,44)) slot(p.item,1,"",p.hint,"",false);
        var lookup=ItemLookup.current;
        lookup.requestRecipes();
        var index=lookup.index();
        List<LootSpotInfo> spots=a.inGame?ItemInspection.visibleSpots(lookup.spots(p.item),this::location,ui("Place_Unknown"),a.details()):List.of();
        List<RecipeInfo> recipes=index==null?List.of():index.recipes(p.item),uses=index==null?List.of():index.uses(p.item);
        if (p.tab<0 && index!=null) p.tab=recipes.isEmpty()?2:0;
        float cell=(width-12)/3;
        for (int i=0;i<3;i++) {
            String name=ui(i==0?"MakeItem":i==1?"UseItem":"FindItem");
            int count=i==0?recipes.size():i==1?uses.size():spots.size();
            if (a.button(x+(cell+6)*i,y+78,cell,36,i==2 && !a.inGame?name:name+" ("+count+")",p.tab==i,true)) {
                p.tab=i; p.filter(""); p.searching=p.detail=false;
            }
        }
        float top=y+132;
        if (p.tab==2) {
            start(p,x,top,end,bottom);
            float row=top-p.scroll;
            if (!p.hint.isBlank()) {
                row+=a.rich(Markup.parse(p.hint),x,row,width-10,false,true)+14; a.rule(x,row,end); row+=12;
            }
            if (spots.isEmpty()) row=paragraph(x,row,width,ui(!a.inGame?"LoadWorldLoot":lookup.loaded(p.item)?"NoSpawns":"LoadingItems"));
            else {
                if (spots.getFirst().weight()==0) {
                    a.write(a.bold,x,row,a.ink,ui("Place_FloorGenerator"));
                    row=paragraph(x,row+25,width,location(spots.getFirst()))+6;
                }
                a.small(x,row,a.muted,ui("Locations"));
                String label=ui("RelativeWeight"); float weightX=end-a.width(a.label,label);
                a.small(weightX,row,a.muted,label);
                if (a.hit(weightX,row,end-weightX,23)) note(ui("RelativeWeightTip"),"");
                row+=27;
                var names=new HashMap<String,Integer>(); double maxWeight=0;
                for (var spot:spots) {
                    if (spot.weight()==0) continue;
                    maxWeight=max(maxWeight,spot.weight());
                    String place=location(spot);
                    int number=names.merge(place,1,Integer::sum);
                    if (number>1) place+=" ("+number+")";
                    a.write(a.bold,x,row,a.ink,a.shorten(a.bold,place,width-173));
                    if (a.details()) a.small(x,row+21,a.muted,a.shorten(a.label,spot.key(),width-173));
                    String weight=number((float)spot.weight());
                    a.small(end-a.width(a.label,weight),row+3,a.sub,weight);
                    a.bar(end-143,row+24,143,ItemInspection.weight(spot.weight(),maxWeight),a.sub);
                    row+=44;
                }
            }
            finish(p,top,row,end,bottom); return;
        }
        var source=p.tab==1?uses:recipes;
        if (!p.detail && (source.size()>8 || p.tab==1)) {
            boolean hot=a.hit(x,top,width,32);
            if (a.click) p.searching=a.pressed(hot);
            a.box(x,top,width,32,a.well,p.searching?a.brass:hot?a.ink:a.rim);
            a.text(x+10,top+6,p.query.isEmpty() && !p.searching?a.muted:a.ink,
                    a.shorten(p.query.isEmpty() && !p.searching?ui("Search"):p.query+(p.searching?"|":""),width-20));
            top+=45;
        }
        var list=source;
        if (!p.query.isEmpty()) {
            if (p.tab==1) {
                if (usesSource!=source || !usesQuery.equals(p.query)) {
                    usesSource=source; usesQuery=p.query;
                    filteredUses=filter(source,p.query);
                }
                list=filteredUses;
            } else list=filter(source,p.query);
        }
        if (list.isEmpty()) {
            paragraph(x,top,width,ui(index==null?"LoadingItems":!p.query.isEmpty()?"Inspector_NoResults":p.tab==1?"NoUses":"WorldItem")); return;
        }
        if (p.tab==1 && !p.detail) {
            start(p,x,top,end,bottom);
            for (int i=max(0,(int)(p.scroll/49));i<list.size();i++) {
                float row=top+i*49-p.scroll;
                if (row>=bottom) break;
                var recipe=list.get(i); boolean hot=a.hit(x,row,width,47);
                if (hot) a.d.addRectFilled(x,row,end,row+47,a.card);
                var output=product(recipe);
                String product=output==null?"":output.items().getFirst();
                if (output!=null) {
                    a.box(x+5,row+7,32,32,a.iconWell,a.rim);
                    a.icon(product,x+21,row+23,24,255);
                    if (a.hit(x,row,42,46)) slot(product,(int)output.count(),"","","",false);
                }
                a.text(x+46,row+5,hot?a.brass:a.ink,a.shorten(recipe.name(),width-82));
                String result=output==null?recipe.category():a.textures.name(product)+"  "+amount(output.count(),output.max(),false);
                if (output==null && recipe.outputs().stream().anyMatch(o->o.mapping()==Mapping.UNKNOWN)) result=ui("UnknownResult");
                if (output!=null && output.mapping()==Mapping.DEFAULT) result+=" ("+ui("DefaultResult")+")";
                a.small(x+46,row+26,a.muted,a.shorten(a.label,result,width-84));
                a.glyph("Forward",end-16,row+23,a.sub); a.rule(x,row+48,end);
                if (a.pressed(hot && hover==null)) {
                    nav.open(p.item,p.hint,1); nav.page().detail=true; nav.page().recipe=source.indexOf(recipe);
                }
            }
            finish(p,top,top+list.size()*49-p.scroll,end,bottom); return;
        }
        p.recipe=max(0,min(p.recipe,list.size()-1));
        var recipe=list.get(p.recipe);
        boolean pager=!p.detail && list.size()>1;
        if (pager) {
            if (a.button(end-144,top,32,30,"<",false,p.recipe>0)) { p.recipe--; p.scroll=0; p.expanded=-1; }
            if (a.button(end-32,top,32,30,">",false,p.recipe<list.size()-1)) { p.recipe++; p.scroll=0; p.expanded=-1; }
            recipe=list.get(p.recipe);
            String count=(p.recipe+1)+" / "+list.size(); a.small(end-72-a.width(a.label,count)/2,top+7,a.sub,count);
        }
        a.write(a.display,x,top+1,a.ink,a.shorten(a.display,recipe.name(),width-(pager?155:0)));
        top+=43;
        start(p,x,top,end,bottom);
        float row=heading(x,top-p.scroll,end,"Ingredients"); int i=0;
        for (var input:recipe.inputs()) {
            row=part(p,i++,x,row,end,input.items(),input.conditional()?ui("ConditionalInput"):input.label(),input,null);
            if (input.consumed()!=null) row=paragraph(x+44,row,width-44,liquid(input.consumed(),false));
            if (input.created()!=null) row=paragraph(x+44,row,width-44,liquid(input.created(),true));
        }
        String needs=requirements(recipe);
        if (!needs.isEmpty()) row=paragraph(x,heading(x,row+12,end,"Requirements"),width,needs);
        row=heading(x,row+12,end,"Result");
        for (var output:recipe.outputs()) {
            row=part(p,i++,x,row,end,output.items(),output.mapping()==Mapping.UNKNOWN?ui("UnknownResult"):output.label(),null,output);
            if (output.created()!=null) row=paragraph(x+44,row,width-44,liquid(output.created(),true));
        }
        if (recipe.outputs().isEmpty()) row=paragraph(x,row,width,ui("NoOutput"));
        finish(p,top,row,end,bottom);
    }
    private static List<RecipeInfo> filter(List<RecipeInfo> source,String query) {
        String needle=query.toLowerCase(Locale.ROOT);
        return source.stream().filter(r->r.name().toLowerCase(Locale.ROOT).contains(needle)).toList();
    }
    private static OutputInfo product(RecipeInfo recipe) {
        for (var out:recipe.outputs()) if (out.mapping()==Mapping.MATCHED || out.mapping()==Mapping.DEFAULT) return out;
        for (var out:recipe.outputs()) if (!out.items().isEmpty()) return out;
        return null;
    }
    private float heading(float x,float y,float end,String key) {
        String title=ui(key).toUpperCase(Locale.ROOT);
        a.write(a.bold,x,y,a.sub,title); a.rule(x+a.width(a.bold,title)+16,y+10,end); return y+30;
    }
    private float paragraph(float x,float y,float width,String text) {
        float size=a.font.getFontSize();
        a.d.addText(a.font,size,x,y,a.sub,text,width-8);
        return y+a.font.calcTextSizeAY(size,Float.MAX_VALUE,width-8,text)+8;
    }
    private float part(Page p,int index,float x,float y,float end,List<String> items,String label,IngredientInfo input,OutputInfo output) {
        int rows=p.expanded==index?items.size():1;
        for (int i=0;i<rows;i++,y+=40) {
            if (y<-40 || y>a.h) continue;
            var q=input!=null?input.amount(items.isEmpty()?null:items.get(i)):new Quantity(output.count(),output.max(),false);
            String amount=amount(q,input!=null?input.fluid():output.fluid());
            boolean group=i==0 && items.size()>1;
            float right=end-max(96,a.width(a.bold,amount)+12);
            if (group && a.hit(right-68,y+5,65,30)) note(ui("AlternativeItems").replace("{count}",Integer.toString(items.size()-1)),"");
            if (group && a.button(right-68,y+5,65,30,p.expanded==index?"-":"+"+(items.size()-1),false,true)) p.expanded=p.expanded==index?-1:index;
            if (group) right-=74;
            String name=Objects.toString(label,"");
            if (!items.isEmpty()) {
                String id=items.get(i); name=a.textures.name(id);
                boolean hot=a.hit(x,y,right-x,40);
                if (hot) { a.d.addRectFilled(x,y,right,y+40,a.card); slot(id,q.partial()?1:(int)q.count(),q.partial()?amount:"","","",false); }
                a.box(x,y+4,32,32,a.iconWell,hot?a.ink:a.rim); a.icon(id,x+16,y+20,24,255);
            }
            String tool=input!=null && input.keep()?" ("+ui("Tool")+")":output!=null && output.mapping()==Mapping.DEFAULT?" ("+ui("DefaultResult")+")":"";
            a.text(x+44,y+10,a.ink,a.shorten(name,right-x-52-a.width(tool))+tool);
            a.write(a.bold,end-a.width(a.bold,amount),y+10,a.ink,amount);
        }
        return y;
    }
    private void start(Page p,float x,float top,float end,float bottom) {
        boolean inside=a.hit(x,top,end-x,bottom-top);
        if (inside) p.scroll=max(0,min(p.limit,p.scroll-a.wheel*48));
        a.blocked=!inside; a.d.pushClipRect(x,top,end,bottom,true);
    }
    private void finish(Page p,float top,float row,float end,float bottom) {
        a.d.popClipRect(); a.blocked=false;
        p.limit=max(0,row+p.scroll-bottom); p.scroll=min(p.scroll,p.limit);
        a.scrollbar(end+10,top,bottom-top,p.scroll,p.limit);
    }
    private void table(float x,float y,float end,float bottom) {
        var list=a.book.tables().get(table.tableId());
        a.write(a.display,x,y+22,a.ink,a.shorten(a.display,a.tr(list.titleKey()),end-x-60));
        float top=y+74;
        double sum=list.entries().stream().mapToDouble(RewardSpec::weight).sum();
        float limit=max(0,list.entries().size()*49-(bottom-top));
        tableScroll=max(0,min(limit,tableScroll-a.wheel*49));
        a.blocked=!a.hit(x,top,end-x,bottom-top); a.d.pushClipRect(x,top,end,bottom,true);
        float row=top-tableScroll;
        for (var r:list.entries()) {
            if (row>=bottom) break;
            if (row+48>=top) {
                if (a.hit(x,row,end-x,47)) { a.d.addRectFilled(x,row,end,row+47,a.card); reward(r,table); }
                if (!r.icon().isBlank()) {
                    a.box(x+2,row+3,40,40,a.iconWell,a.rim);
                    a.icon(r.icon(),x+22,row+23,32,255);
                }
                a.text(x+48,row+13,a.ink,a.shorten(a.itemName(r),end-x-140));
                if (table.type()!=RewardType.ALL_TABLE) {
                    String percent=round(100*r.weight()/sum)+"%";
                    a.small(end-a.width(a.label,percent)-6,row+15,a.sub,percent);
                }
                a.rule(x,row+48,end);
            }
            row+=49;
        }
        a.d.popClipRect(); a.blocked=false; a.scrollbar(end+10,top,bottom-top,tableScroll,limit);
    }
}
