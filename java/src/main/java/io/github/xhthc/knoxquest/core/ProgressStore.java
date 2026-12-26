package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;

/** Player intents. A synchronized client can publish server replies instead of applying them locally. */
public interface ProgressStore {
    RenderSnapshot getSnapshot();
    void toggleCheck(String quest, String task);
    void choose(String quest, String reward, int option);
    void claim(String quest);
    void claimAll();
    void pin(String quest);
    void preview(String quest);
}
