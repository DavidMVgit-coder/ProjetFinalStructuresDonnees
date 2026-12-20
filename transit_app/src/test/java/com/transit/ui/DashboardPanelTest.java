package com.transit.ui;

import com.transit.engine.Event;
import com.transit.engine.Simulation;
import com.transit.engine.Snapshot;
import com.transit.model.TestMaps;
import com.transit.settings.Settings;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.Point;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardPanelTest {

    @Test
    void scrollingToTheBottomShowsTheEntireLastEvent() throws Exception {
        Simulation simulation = new Simulation(TestMaps.street(), Settings.defaults());
        Snapshot snapshot = withFullJournal(simulation.snapshot());

        SwingUtilities.invokeAndWait(() -> {
            DashboardPanel dashboard = new DashboardPanel(simulation);
            StudentPanel student = Arrays.stream(dashboard.getComponents())
                    .filter(StudentPanel.class::isInstance).map(StudentPanel.class::cast)
                    .findFirst().orElseThrow();
            student.refresh(snapshot);

            JScrollPane scroll = new JScrollPane(dashboard);
            scroll.setSize(320, 650);
            scroll.doLayout();
            var viewport = scroll.getViewport();
            viewport.doLayout();
            dashboard.doLayout();
            student.doLayout();

            String lastEvent = snapshot.recentEvents().getLast().text();
            JLabel label = Arrays.stream(student.getComponents())
                    .filter(JLabel.class::isInstance).map(JLabel.class::cast)
                    .filter(row -> row.getText().contains(lastEvent)).findFirst().orElseThrow();
            viewport.setViewPosition(new Point(0, dashboard.getHeight() - viewport.getHeight()));
            var bounds = SwingUtilities.convertRectangle(student, label.getBounds(), dashboard);
            assertTrue(label.isVisible() && bounds.height >= label.getPreferredSize().height
                            && viewport.getViewRect().contains(bounds),
                    () -> "Dernier événement " + bounds + ", zone visible " + viewport.getViewRect());
        });
    }

    private static Snapshot withFullJournal(Snapshot initial) {
        List<Event> events = IntStream.rangeClosed(1, 10)
                .mapToObj(id -> new Event(11 - id, "Client " + (10000 + id) + " change de ligne à l'arrêt 123"))
                .toList();
        Map<Integer, Integer> waitingByLine = Map.of(
                1, 2, 2, 3, 3, 1, 4, 2, 5, 1, 6, 2, 7, 1, 8, 3, 9, 2, 10, 1);
        return new Snapshot(10, initial.vehicles(), initial.waiting(), waitingByLine,
                initial.stats(), events, initial.publishedAtNanos(), initial.tickPeriodNanos());
    }
}
