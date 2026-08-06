package bob.platformer.engine.menu;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import org.junit.jupiter.api.Test;
import testsupport.AcceptanceTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class MenusTest extends AcceptanceTest {

    private static class TestMenu extends AbstractMenu {
        TestMenu(int controlToggle) {
            super(controlToggle);
        }
    }

    @Test
    void selectMenuMarksItAsSelected() {
        TestMenu menu = new TestMenu(Input.Keys.F5);

        assertThat(Menus.isSelected(menu)).isFalse();

        Menus.selectMenu(menu);

        assertThat(Menus.isSelected(menu)).isTrue();
    }

    @Test
    void isSelectedIsFalseForAnUnselectedMenu() {
        TestMenu menuA = new TestMenu(Input.Keys.F5);
        TestMenu menuB = new TestMenu(Input.Keys.F6);

        Menus.selectMenu(menuA);

        assertThat(Menus.isSelected(menuB)).isFalse();
    }

    @Test
    void controlsDispatchesToEveryRegisteredMenu() {
        when(Gdx.input.isKeyJustPressed(Input.Keys.F5)).thenReturn(true);

        TestMenu menuA = new TestMenu(Input.Keys.F5);
        TestMenu menuB = new TestMenu(Input.Keys.F6);

        Menus.controls();

        assertThat(Menus.isSelected(menuA)).isTrue();
        assertThat(Menus.isSelected(menuB)).isFalse();
    }

    @Test
    void escapeKeyClearsTheSelectedMenu() {
        TestMenu menu = new TestMenu(Input.Keys.F5);
        Menus.selectMenu(menu);
        assertThat(Menus.isSelected(menu)).isTrue();

        when(Gdx.input.isKeyJustPressed(Menus.CONTROL_CLOSE_MENU)).thenReturn(true);

        Menus.controls();

        assertThat(Menus.isSelected(menu)).isFalse();
    }

}
