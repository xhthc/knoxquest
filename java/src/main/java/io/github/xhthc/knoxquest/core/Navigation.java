package io.github.xhthc.knoxquest.core;

import java.util.ArrayList;

public final class Navigation {
    public record Page(String chapter, String quest) {}
    private final ArrayList<Page> pages=new ArrayList<>();
    private int index=-1;

    public void visit(String chapter, String quest) {
        var page=new Page(chapter,quest);
        if (index>=0 && pages.get(index).equals(page)) return;
        pages.subList(index+1,pages.size()).clear();
        pages.add(page);
        if (pages.size()>128) pages.removeFirst();
        index=pages.size()-1;
    }
    public boolean canBack() { return index>0; }
    public boolean canForward() { return index+1<pages.size(); }
    public Page goBack() { return canBack()?pages.get(--index):null; }
    public Page goForward() { return canForward()?pages.get(++index):null; }
}
