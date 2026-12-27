package io.github.xhthc.knoxquest.editor;

import io.github.xhthc.knoxquest.core.PackLoader;
import java.io.IOException;
import java.util.*;

/** Closed document shapes for transfers. PackLoader checks gameplay rules, references and the DAG. */
public final class PackSchema {
    private PackSchema() {}
    private record Shape(Set<String> required,Set<String> fields) {
        Shape(String required,String optional) {
            this(Set.of(required.split(" ")),Set.of((required+" "+optional).trim().split(" ")));
        }
    }
    private static final Shape PACK=new Shape("id nameKey author version priority","requiresMods replacesPacks nodePresets defaultLanguage");
    private static final Shape GROUP=new Shape("id titleKey order icon","accentHex titleColor defaultCollapsed requiresMods");
    private static final Shape CHAPTER=new Shape("id groupId titleKey icon order quests","titleColor nodePresets autofocusQuestId sequentialTasks canvasLabels defaultShape defaultSize bgTint hideUntilUnlocked requiresMods zones quest_links");
    private static final Shape LABEL=new Shape("id textKey x y","color scale lockPosition clickQuestId");
    private static final Shape ZONE=new Shape("id labelKey x y w h tintHex","unlockQuestId hideUntilUnlocked");
    private static final Shape LINK=new Shape("questId x y","");
    private static final Shape QUEST=new Shape("id titleKey descKey icon tasks","chapterId subtitleKey x y size shape nodePreset iconScale hideDependentLines sequentialTasks maxCompletableDependents hideExcludedDependents tags optional tier dependencies dependencyMode minRequiredDependencies hideUntilDepsComplete hideDependencyLines hideLockIcon autoClaim repeatable requiresMods cooldownSeconds schedule rewards");
    private static final Shape TASK=new Shape("id type","labelKey hintKey icon item count items targets window level amount perk fluid stage action x y z radius consume optional bonusRewards target animalType unit orGroup location");
    private static final String REWARD_FIELDS="teamReward tableId count amount perk labelKey hintKey icon item recipe fluid fluidAmount title stage trait x y w h";
    private static final Shape REWARD=new Shape("id type","weight "+REWARD_FIELDS);
    private static final Shape ENTRY=new Shape("type weight","id "+REWARD_FIELDS);
    private static final Shape TABLE=new Shape("id titleKey entries","rolls");
    private static final Shape EMERGENCY=new Shape("id item labelKey cooldownSeconds","count");
    private static final Shape PRESET=new Shape(Set.of(),Set.of("shape","size","iconScale"));

    public static void validate(Map<String,Object> doc) throws IOException {
        try {
            check(doc.get("pack"),PACK);
            array(doc.get("groups"),GROUP); array(doc.get("chapters"),CHAPTER);
            array(doc.get("tables"),TABLE); array(doc.get("emergency"),EMERGENCY);
            PackLoader.validateDocument(doc);
        } catch (ClassCastException | NullPointerException ex) { throw new IllegalArgumentException("Invalid pack field",ex); }
    }
    private static void array(Object value,Shape shape) {
        if (!(value instanceof List<?> list) || list.isEmpty() && (shape==GROUP || shape==CHAPTER || shape==QUEST || shape==TASK || shape==ENTRY))
            throw new IllegalArgumentException("Invalid pack array");
        for (Object row:list) check(row,shape);
    }
    private static void check(Object value,Shape shape) {
        if (!(value instanceof Map<?,?> m) || !m.keySet().containsAll(shape.required) || !shape.fields.containsAll(m.keySet()))
            throw new IllegalArgumentException("Missing or unknown field in "+(value instanceof Map<?,?> row?row.get("id"):"pack"));
        m.forEach((name,v)->{
            String key=(String)name;
            switch (key) {
                case "quests" -> array(v,QUEST);
                case "tasks" -> array(v,TASK);
                case "rewards","bonusRewards" -> array(v,REWARD);
                case "entries" -> array(v,ENTRY);
                case "zones" -> array(v,ZONE);
                case "canvasLabels" -> array(v,LABEL);
                case "quest_links" -> array(v,LINK);
                case "nodePresets" -> ((Map<?,?>)v).forEach((id,p)->{ PackWriter.id(id); check(p,PRESET); });
                case "id","questId","groupId","chapterId","tableId","clickQuestId","unlockQuestId","autofocusQuestId","nodePreset" -> PackWriter.id(v);
                case "tags","items","targets","dependencies","requiresMods","replacesPacks" -> {
                    for (Object item:(List<?>)v) text(key,item,false);
                }
                case "teamReward","repeatable","defaultCollapsed","sequentialTasks","lockPosition","hideUntilUnlocked","consume","optional","hideDependentLines","hideExcludedDependents","hideUntilDepsComplete","hideDependencyLines","hideLockIcon","autoClaim" -> {
                    if (!(v instanceof Boolean)) throw new IllegalArgumentException("Invalid "+key);
                }
                case "x","y","z","w","h","weight","amount","level","count","rolls","order","priority","scale","defaultSize","iconScale","size","fluidAmount","radius","cooldownSeconds","minRequiredDependencies","maxCompletableDependents" -> {
                    if (!(v instanceof Number n) || !Float.isFinite(n.floatValue())) throw new IllegalArgumentException("Invalid "+key);
                    if (key.equals("radius") && n.doubleValue()<0 || key.equals("z") && n.doubleValue()!=n.intValue())
                        throw new IllegalArgumentException("Invalid "+key);
                    if ((shape==REWARD || shape==ENTRY) && (key.equals("w") || key.equals("h"))
                            && (n.intValue()<1 || n.intValue()!=n.doubleValue())) throw new IllegalArgumentException("Invalid "+key);
                    if (Set.of("count","amount","level","rolls","maxCompletableDependents").contains(key)
                            && (n.intValue()<=0 || n.intValue()!=n.doubleValue())) throw new IllegalArgumentException("Invalid "+key);
                }
                default -> text(key,v,(key.equals("labelKey") || key.equals("hintKey")) && (shape==TASK || shape==REWARD || shape==ENTRY));
            }
        });
    }
    private static void text(String key,Object value,boolean blank) {
        if (!(value instanceof String s) || !blank && s.isBlank() || s.length()>1024 || s.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid "+key);
    }
}
