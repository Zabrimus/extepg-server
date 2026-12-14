package extepg.gui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class GuiLoad {

    private GuiLoad() {
    }

    static <T> List<T> orEmpty(Supplier<List<T>> loader) {
        try {
            return loader.get();
        } catch (IllegalStateException e) {
            showError(e);
            return new ArrayList<>();
        }
    }

    static <T> void refresh(Supplier<List<T>> loader, Consumer<List<T>> apply) {
        List<T> values;
        try {
            values = loader.get();
        } catch (IllegalStateException e) {
            showError(e);
            return;
        }

        apply.accept(values);
    }

    static <T> void refreshInBackground(UI ui, Sequence sequence, Supplier<List<T>> loader, Consumer<List<T>> apply) {
        if (sequence.pending.getAndIncrement() > 0) {
            return;
        }

        try {
            int covered;
            do {
                covered = sequence.pending.get();

                List<T> values;
                try {
                    values = loader.get();
                } catch (IllegalStateException e) {
                    ui.access(() -> showError(e));
                    continue;
                }
                ui.access(() -> apply.accept(values));
            } while (sequence.pending.addAndGet(-covered) > 0);
        } catch (UIDetachedException e) {
            sequence.pending.set(0);
        } catch (RuntimeException e) {
            sequence.pending.set(0);
            throw e;
        }
    }

    private static void showError(RuntimeException e) {
        I18n.showError(e);
    }

    static final class Sequence {
        private final AtomicInteger pending = new AtomicInteger();
    }
}
