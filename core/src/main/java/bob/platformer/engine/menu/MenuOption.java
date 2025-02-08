package bob.platformer.engine.menu;

import java.util.function.Supplier;

public class MenuOption {

    private final Supplier<String> displayText;
    private final Runnable clickAction;

    public MenuOption(Supplier<String> displayText, Runnable clickAction) {
        this.displayText = displayText;
        this.clickAction = clickAction;
    }

    public String getDisplayText() {
        return displayText.get();
    }

    public void runAction() {
        clickAction.run();
    }

    public Runnable getClickAction() {
        return clickAction;
    }


}
