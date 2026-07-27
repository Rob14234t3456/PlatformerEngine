package bob.platformer.engine.menu;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class MenuOptionTest {

    @Test
    void runActionInvokesTheSuppliedClickAction() {
        AtomicBoolean invoked = new AtomicBoolean(false);
        MenuOption option = new MenuOption(() -> "Play", () -> invoked.set(true));

        option.runAction();

        assertThat(invoked).isTrue();
    }

    @Test
    void displayTextReturnsWhateverTheSupplierProvides() {
        MenuOption option = new MenuOption(() -> "Settings", () -> {
        });

        assertThat(option.displayText().get()).isEqualTo("Settings");
    }

}
