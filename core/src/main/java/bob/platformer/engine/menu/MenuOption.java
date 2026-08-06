package bob.platformer.engine.menu;

import java.util.function.Supplier;

public record MenuOption(Supplier<String> displayText, Runnable clickAction) {

    public void runAction() {
        clickAction.run();
    }

}
