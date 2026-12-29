package io.github.xhthc.knoxquest;

import io.github.xhthc.knoxquest.runtime.ItemLookup;
import io.github.xhthc.knoxquest.runtime.RecipeIndex;
import io.github.xhthc.knoxquest.runtime.RecipeIndex.*;
import java.util.*;
import zombie.entity.components.crafting.FluidMatchMode;
import zombie.entity.components.crafting.ItemApplyMode;
import zombie.entity.components.crafting.recipe.OutputMapper;
import zombie.entity.components.crafting.recipe.OutputMapper.OutputEntree;
import zombie.entity.components.fluids.Fluid;
import zombie.entity.components.resources.ResourceType;
import zombie.scripting.entity.components.crafting.*;
import zombie.scripting.objects.*;

/** Run with the client and the B42 JAR. The fixtures are post-load script objects, with no Lua runtime. */
public final class RecipeRegressionTests {
    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void set(Object target,String field,Object value) throws Exception {
        var f=target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target,value);
    }
    private static <T> T script(CraftRecipe recipe,Class<T> cls,ResourceType type,float amount) throws Exception {
        var ctor=cls.getDeclaredConstructor(CraftRecipe.class,ResourceType.class);
        ctor.setAccessible(true);
        var script=ctor.newInstance(recipe,type);
        set(script,"amount",amount);
        set(script,"maxamount",amount);
        return script;
    }
    private static CraftRecipe recipe(String name) {
        var recipe=new CraftRecipe();
        recipe.overrideTranslationName(name);
        return recipe;
    }
    private static Item item(String id) {
        var item=new Item();
        item.moduleDotType=id;
        return item;
    }
    private static InputScript input(CraftRecipe recipe,float count,String... ids) throws Exception {
        var in=script(recipe,InputScript.class,ResourceType.Item,count);
        set(in,"items",new ArrayList<>(List.of(ids)));
        set(in,"itemScriptCache",Arrays.stream(ids).map(RecipeRegressionTests::item).toList());
        recipe.getInputs().add(in);
        return in;
    }
    private static OutputMapper output(CraftRecipe recipe,float count,String fallback) throws Exception {
        var out=script(recipe,OutputScript.class,ResourceType.Item,count);
        var mapper=new OutputMapper("test");
        if (fallback!=null) {
            var entry=new OutputEntree();
            entry.result=item(fallback);
            set(mapper,"defaultOutputEntree",entry);
            mapper.getResultItems().add(entry.result);
        }
        set(out,"outputMapper",mapper);
        recipe.getOutputs().add(out);
        return mapper;
    }
    private static void rule(OutputMapper mapper,String result,String... pattern) {
        var entry=new OutputEntree();
        entry.result=item(result);
        for (String id:pattern) entry.pattern.add(item(id));
        mapper.getEntrees().add(entry);
        mapper.getResultItems().add(entry.result);
    }
    private static RecipeIndex index(CraftRecipe... scripts) throws Exception {
        var method=ItemLookup.class.getDeclaredMethod("craft",CraftRecipe.class,Map.class);
        method.setAccessible(true);
        var index=new RecipeIndex();
        for (var script:scripts) index.add(()->{
            try { return (RecipeInfo)method.invoke(null,script,new HashMap<>()); }
            catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        });
        return index;
    }
    private static void packing() throws Exception {
        var pack=recipe("Pack");
        var soap=input(pack,6,"Base.FishingHook","Base.Soap2");
        set(soap,"amounts",new ArrayList<>(List.of(10f,12f)));
        set(soap,"maxamounts",new ArrayList<>(List.of(10f,12f)));
        var boxes=output(pack,1,null);
        rule(boxes,"Box.Hooks","Base.FishingHook");
        rule(boxes,"Box.Soap","Base.Soap2");
        var unpack=recipe("Unpack");
        input(unpack,1,"Base.AdhesiveTapeBox","Box.Soap");
        var contents=output(unpack,12,null);
        rule(contents,"Base.Scotchtape","Base.AdhesiveTapeBox");
        rule(contents,"Base.Soap2","Box.Soap");
        var index=index(pack,unpack);
        boxes.getEntrees().clear();
        contents.getEntrees().getLast().pattern.clear();
        check(index.indexedRecipes()==2 && index.skippedRecipes()==0,"packing scripts");
        for (boolean packing:List.of(true,false)) {
            String id=packing?"Base.Soap2":"Box.Soap",result=packing?"Box.Soap":"Base.Soap2";
            var views=index.recipes(result);
            check(views.size()==1 && views.equals(index.uses(id)),"two directions: "+id);
            var in=views.getFirst().inputs().getFirst();
            var out=views.getFirst().outputs().getFirst();
            check(in.items().equals(List.of(id)) && out.items().equals(List.of(result)),"pair: "+id);
            check(in.count()==(packing?12:1) && in.max()==in.count() && out.count()==(packing?1:12),"quantity: "+id);
        }
    }
    private static void wildcard() throws Exception {
        var recipe=recipe("Dismantle");
        var tool=input(recipe,1,"Base.Screwdriver");
        set(tool,"itemApplyMode",ItemApplyMode.Keep);
        var any=input(recipe,1,"Base.Soap2","Base.Cassette");
        set(any,"acceptsAnyItem",true);
        set(recipe,"luaCalls",new HashMap<>(Map.of(CraftRecipe.LuaCall.OnTest,"never.run")));
        output(recipe,1,"Base.Scrap");
        var index=index(recipe);
        check(index.uses("Base.Soap2").isEmpty(),"OnTest wildcard leaked");
        check(index.uses("Base.Screwdriver").size()==1,"explicit tool lost");
        var restricted=index.recipes("Base.Scrap").getFirst().inputs().getLast();
        check(restricted.conditional() && restricted.items().isEmpty(),"restricted slot must remain visible");
        set(recipe,"luaCalls",new HashMap<>());
        check(index(recipe).uses("Base.Soap2").size()==1,"ungated wildcard lost");
    }
    private static Fluid liquid(String id,String label) throws Exception {
        var ctor=Fluid.class.getDeclaredConstructor(String.class);
        ctor.setAccessible(true);
        Fluid fluid=ctor.newInstance(id);
        var script=new FluidDefinitionScript() {};
        var display=FluidDefinitionScript.class.getDeclaredField("displayName");
        display.setAccessible(true);
        display.set(script,label);
        set(fluid,"script",script);
        return fluid;
    }
    private static void fluids() throws Exception {
        var recipe=recipe("Cure");
        var vessel=input(recipe,1,"Base.Bottle");
        var water=script(recipe,InputScript.class,ResourceType.Fluid,1);
        set(water,"fluidMatchMode",FluidMatchMode.Mixture);
        set(water,"originalLine","fluid 1 categories[Water] mode:mixture");
        water.getPossibleInputFluids().add(liquid("Water","Eau"));
        var filter=InputScript.class.getDeclaredField("fluidFilter");
        filter.setAccessible(true);
        set(filter.get(water),"cachedFilterDisplayName","Water category");
        set(vessel,"consumeFromItemScript",water);
        var alcohol=script(recipe,InputScript.class,ResourceType.Fluid,.2f);
        alcohol.getPossibleInputFluids().add(liquid("RubbingAlcohol","Alcool"));
        set(filter.get(alcohol),"cachedFilterDisplayName","Alcool");
        set(input(recipe,1,"Base.Flask"),"consumeFromItemScript",alcohol);
        var fill=script(recipe,OutputScript.class,ResourceType.Fluid,.125f);
        set(fill,"fluid",liquid("Juice","Jus"));
        set(vessel,"createToItemScript",fill);
        output(recipe,1,"Base.Spray");
        var spray=script(recipe,OutputScript.class,ResourceType.Fluid,.25f);
        set(spray,"fluid",liquid("Cure","Remedy"));
        set(recipe.getOutputs().getFirst(),"createToItemScript",spray);
        var view=index(recipe).recipes("Base.Spray").getFirst();
        check(view.inputs().size()==2 && view.outputs().size()==1,"children must not be repeated");
        var first=view.inputs().getFirst();
        check(first.consumed().equals(new FluidInfo("Eau",1,1,"Water category","Mixture")),"water filter");
        check(view.inputs().getLast().consumed().equals(new FluidInfo("Alcool",.2f,.2f,"Alcool","Exact")),"alcohol");
        check(first.created().count()==.125f && first.created().label().equals("Jus"),"return to input vessel");
        var result=view.outputs().getFirst().created();
        check(result.count()==.25f && result.label().equals("Remedy"),"fill output vessel");
    }
    private static void quantities() throws Exception {
        var recipe=recipe("Framepack");
        var binding=input(recipe,2,"Base.DuctTape","Base.Rope","Base.Twine");
        var tape=binding.getPossibleInputItems().getFirst();
        tape.setItemType(ItemType.DRAINABLE);
        tape.setUseDelta(.1f);
        set(binding,"amounts",new ArrayList<>(List.of(3f,1f,2f)));
        set(binding,"maxamounts",new ArrayList<>(List.of(4f,1f,2f)));
        output(recipe,1,"Base.Pack");
        var in=index(recipe).recipes("Base.Pack").getFirst().inputs().getFirst();
        check(in.count()==3 && in.max()==4,"primary override lost");
        check(in.amount("Base.DuctTape").equals(new Quantity(3,4,true)),"drainable range");
        check(in.amount("Base.Rope").equals(new Quantity(1,1,false)),"rope amount");
        check(in.amount("Base.Twine").equals(new Quantity(2,2,false)),"default amount");
    }
    private static void branches() throws Exception {
        var recipe=recipe("Seed packets");
        var tool=input(recipe,1,"Base.Saw","Base.GardenSaw");
        set(tool,"itemApplyMode",ItemApplyMode.Keep);
        var extra=input(recipe,1,"Base.SeedA","Base.Twine");
        var seed=input(recipe,5,"Base.SeedA","Base.SeedB","Base.SeedC");
        set(seed,"originalLine","item 5 tags[seed] mappers[packet;other]");
        var bag=input(recipe,1,"Base.BagA","Base.BagB");
        set(bag,"originalLine","item 1 tags[bag] mappers[packet;other]");
        var packets=output(recipe,1,null);
        set(recipe.getOutputs().getFirst(),"originalLine","item 1 mapper:packet");
        rule(packets,"Base.Full","Base.BagA","Base.SeedA");
        rule(packets,"Base.Full","Base.BagB","Base.SeedB");
        rule(packets,"Base.Different","Base.BagB","Base.SeedC");
        var other=output(recipe,2,null);
        set(recipe.getOutputs().getLast(),"originalLine","item 2 mapper:other");
        rule(other,"Base.Left","Base.SeedA","Base.BagA");
        rule(other,"Base.Right","Base.SeedB","Base.BagB");
        rule(other,"Base.Right","Base.SeedC","Base.BagB");
        output(recipe,1,"Base.Scrap");
        var index=index(recipe);
        check(index.indexedRecipes()==1 && index.recipes("Base.Full").size()==2,"duplicate result lost");
        check(index.uses("Base.BagB").size()==2 && index.recipes("Base.Right").size()==2,"ambiguous input");
        var a=index.recipes("Base.Left").getFirst();
        check(a.inputs().getFirst().keep() && a.inputs().getFirst().items().size()==2 && !index.uses("Base.Saw").isEmpty(),"common tool");
        check(a.inputs().get(1).items().size()==extra.getPossibleInputItems().size(),"unrelated overlapping slot");
        check(a.inputs().get(2).items().equals(List.of("Base.SeedA")) && a.inputs().get(3).items().equals(List.of("Base.BagA")),"ordered pattern vs slots");
        check(a.outputs().getFirst().items().equals(List.of("Base.Full")) && a.outputs().getLast().items().equals(List.of("Base.Scrap")),"co-products");
        check(a.outputs().getFirst().mapping()==Mapping.MATCHED,"matched branch");
    }
    private static void defaults() throws Exception {
        var exhaustive=recipe("All mapped");
        input(exhaustive,1,"Base.A");
        var choices=output(exhaustive,1,"Base.Default");
        rule(choices,"Base.B","Base.A"); rule(choices,"Base.Invalid","Base.Absent");
        output(exhaustive,1,"Base.Fixed");
        var full=index(exhaustive);
        check(full.recipes("Base.B").size()==1 && full.recipes("Base.Fixed").size()==1,"lost valid outputs");
        check(full.recipes("Base.Default").isEmpty() && full.recipes("Base.Invalid").isEmpty(),"unreachable output indexed");
        var paired=recipe("Paired default");
        set(input(paired,1,"Base.A","Base.B"),"originalLine","item 1 mappers[pair;side]");
        set(input(paired,1,"Base.X"),"originalLine","item 1 mappers[pair;side]");
        var pair=output(paired,1,"Base.Q");
        set(paired.getOutputs().getFirst(),"originalLine","item 1 mapper:pair");
        rule(pair,"Base.P","Base.A","Base.X");
        var mixed=index(paired);
        check(mixed.recipes("Base.Q").size()==1 && mixed.recipes("Base.Q").equals(mixed.uses("Base.B")),"missing two-slot default");
        check(mixed.uses("Base.X").size()==2 && mixed.uses("Base.B").getFirst().outputs().getFirst().mapping()==Mapping.DEFAULT,"wrong default assignment");
        rule(pair,"Base.Other","Base.B");
        check(index(paired).recipes("Base.Q").isEmpty(),"shorter pattern rules out default");
        var side=output(paired,1,null);
        set(paired.getOutputs().getLast(),"originalLine","item 1 mapper:side");
        rule(side,"Base.R","Base.B","Base.X");
        var shared=index(paired);
        check(shared.recipes("Base.Q").isEmpty() && shared.recipes("Base.R").getFirst().outputs().getFirst().items().equals(List.of("Base.Other")),
                "shared slots hid a shorter co-product rule");
        var recipe=recipe("Bags");
        input(recipe,1,"Base.Tarp","Base.Leather");
        var mapper=output(recipe,1,"Base.Pack");
        rule(mapper,"Base.TarpPack","Base.Tarp");
        var index=index(recipe);
        var view=index.uses("Base.Leather").getFirst();
        check(view.outputs().getFirst().mapping()==Mapping.DEFAULT && index.recipes("Base.Pack").equals(List.of(view)),"explicit default");
        check(view.inputs().getFirst().items().equals(List.of("Base.Leather")),"default applied to mapped input");
        set(mapper,"defaultOutputEntree",null);
        mapper.getResultItems().removeFirst();
        var unknown=index(recipe).uses("Base.Leather").getFirst().outputs().getFirst();
        check(unknown.mapping()==Mapping.UNKNOWN && unknown.items().isEmpty(),"invented unmatched product");
        var unresolved=recipe("Unresolved");
        input(unresolved,1,"Base.Log");
        output(unresolved,1,null);
        var out=unresolved.getOutputs().getFirst();
        set(out,"originalLine","item 1 mapper:missing");
        set(out,"outputMapper",null);
        check(index(unresolved).uses("Base.Log").getFirst().outputs().getFirst().mapping()==Mapping.UNKNOWN,"missing mapper");
    }
    private static void overlap() throws Exception {
        var recipe=recipe("Bag and seed");
        input(recipe,1,"Base.A","Base.B");
        input(recipe,1,"Base.A","Base.C");
        var combined=output(recipe,1,null);
        rule(combined,"Base.Pair","Base.A","Base.B");
        rule(combined,"Base.Twin","Base.A","Base.A");
        var side=output(recipe,2,"Base.Remnant");
        rule(side,"Base.Stem","Base.B");
        var view=index(recipe).recipes("Base.Pair").getFirst();
        check(view.inputs().getFirst().items().equals(List.of("Base.B")) && view.inputs().getLast().items().equals(List.of("Base.A")),"distinct slot matching");
        check(view.outputs().getLast().items().equals(List.of("Base.Stem")),"subset co-product");
        check(index(recipe).recipes("Base.Twin").size()==1,"identical patterns must not duplicate branches");
    }
    private static void scale() throws Exception {
        var tagged=recipe("Tagged");
        var tag=input(tagged,5,java.util.stream.IntStream.range(0,320).mapToObj(i->"Base.T"+i).toArray(String[]::new));
        tag.getItemTags().add(ItemTag.AMMO);
        rule(output(tagged,1,null),"Base.Last","Base.T319");
        var last=index(tagged).uses("Base.T319").getFirst();
        check(last.inputs().getFirst().count()==5 && last.outputs().getFirst().items().equals(List.of("Base.Last")),"mapper input beyond sample");
        var recipe=recipe("Independent outputs");
        for (String prefix:List.of("A","B")) {
            var ids=new String[209];
            var mapper=output(recipe,1,null);
            for (int i=0;i<ids.length;i++) {
                ids[i]=prefix+".In"+i;
                rule(mapper,prefix+".Result"+(i%10),ids[i]);
            }
            input(recipe,1,ids);
        }
        var index=index(recipe);
        check(index.recipes("A.Result0").size()==21 && index.uses("B.In208").size()==1,"independent mappers multiplied");
        var view=index.uses("B.In208").getFirst();
        check(view.inputs().getFirst().items().size()==209 && view.outputs().getLast().items().equals(List.of("B.Result8")),"independent slots");
        var small=recipe("Batch");
        var mapper=output(small,1,null);
        input(small,1,"Base.A","Base.B");
        rule(mapper,"Base.One","Base.A");
        rule(mapper,"Base.Two","Base.A");
        rule(mapper,"Base.Three","Base.B");
        var batch=new CraftRecipe[796];
        Arrays.fill(batch,small);
        index=index(batch);
        check(index.indexedRecipes()==batch.length && index.uses("Base.A").size()==2*batch.length,"ambiguous batch");
    }
    private static void isolation() throws Exception {
        var broken=recipe("Bad amount");
        var in=input(broken,1,"Base.First","Base.Last");
        set(in,"amounts",new ArrayList<>(List.of(1f,Float.NaN)));
        output(broken,1,"Base.Bad");
        var good=recipe("Valid");
        input(good,1,"Base.Log");
        output(good,3,"Base.Plank");
        var malformed=recipe("Pathological mapper");
        for (int i=0;i<13;i++) input(malformed,1,"Base.Looped");
        rule(output(malformed,1,null),"Base.Impossible",Collections.nCopies(13,"Base.Looped").toArray(String[]::new));
        var index=index(broken,null,malformed,good);
        check(index.skippedRecipes()==3 && index.indexedRecipes()==1,"malformed declaration isolation");
        check(index.uses("Base.Looped").isEmpty(),"partial mapper");
        check(index.uses("Base.First").isEmpty() && index.recipes("Base.Bad").isEmpty() && index.recipes("Base.Plank").size()==1,"partial index");
        var damaged=recipe("Bad row");
        input(damaged,1,"Base.Log");
        var mapper=output(damaged,1,null);
        rule(mapper,"Base.Plank","Base.Log");
        rule(mapper,null,"Base.Log");
        rule(mapper,"Base.Invalid",(String)null);
        mapper.getEntrees().add(null);
        index=index(damaged);
        check(index.recipes("Base.Plank").size()==1 && index.recipes("Base.Invalid").isEmpty() && index.uses("Base.Log").size()==1,"damaged entry affected its neighbors");
    }
    private static void floor() {
        var lookup=new ItemLookup();
        lookup.spots("Base.Generator");
        lookup.receive("Base.Generator","Floor:Generator\t0\nFloor:Other\t0\nFloor:Generator\t-1\nOther\tNaN\nCrate\t2");
        check(lookup.spots("Base.Generator").equals(List.of(new LootSpotInfo("Floor:Generator",0),new LootSpotInfo("Crate",2))),"floor hint");
    }
    private static void timeSlicedBuild() throws Exception {
        var scripts = new ArrayList<CraftRecipe>();
        for (int i = 0; i < 6; i++) {
            var r = recipe("Sliced " + i);
            input(r, 1, "Base.In" + i);
            output(r, 1, "Base.Out" + i);
            scripts.add(r);
        }
        var lookup = new ItemLookup();
        var start = ItemLookup.class.getDeclaredMethod("startBuild", List.class, List.class);
        var step = ItemLookup.class.getDeclaredMethod("stepBuild", long.class);
        start.setAccessible(true);
        step.setAccessible(true);
        start.invoke(lookup, scripts, List.of());
        int frames = 0;
        while (!(boolean) step.invoke(lookup, 0L)) {
            frames++;
            check(lookup.index() == null, "P1-10: partial RecipeIndex exposed before build finished");
            if (frames > 32) throw new AssertionError("P1-10: incremental build did not converge");
        }
        check(frames >= 5, "P1-10: 0ns budget should slice across frames (got " + frames + ")");
        check(lookup.index() != null && lookup.index().indexedRecipes() == 6, "P1-10: missing sliced recipes");
        var preserved = ItemLookup.preservingRecipes(lookup);
        check(preserved != lookup && preserved.index() == lookup.index(), "P1-10: preservingRecipes lost RecipeIndex");
    }
    public static void main(String[] args) throws Exception {
        packing(); branches(); defaults(); isolation(); wildcard(); fluids(); quantities(); floor(); scale(); overlap(); timeSlicedBuild();
        System.out.println("[PASS] B42 recipe projections, conditional inputs, fluids, quantities, floor hint and time-sliced build");
    }
}
