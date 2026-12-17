package com.transit.map;

import com.transit.map.CityReport.LineLength;
import com.transit.map.CityReport.LineStops;
import com.transit.model.BusLine;
import com.transit.model.CityMap;
import com.transit.model.TestMaps;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CityReportTest {

    @Test
    void crossCityHasThreeAndFourStops(@TempDir Path dir) throws SQLException {
        try (Connection conn = saved(TestMaps.cross(), dir)) {
            // Ligne 7 : 4 intersections ; ligne 5 : le nœud 1 est un ROAD_POINT, donc 3 arrêts.
            assertEquals(List.of(new LineStops(7, 4), new LineStops(5, 3)), CityReport.stopsPerLine(conn));
        }
    }

    @Test
    void sqlStopsMatchJavaStopsOnTheDefaultCity(@TempDir Path dir) throws SQLException {
        CityMap map = TestMaps.defaultCity();
        Map<Integer, Integer> javaStops = map.busLines().stream().collect(Collectors.toMap(BusLine::number,
                l -> (int) l.nodeIds().stream().filter(map::isStop).count()));
        int javaLongest = map.busLines().stream().mapToInt(l -> l.nodeIds().size()).max().orElseThrow();

        try (Connection conn = saved(map, dir)) {
            List<LineStops> sqlStops = CityReport.stopsPerLine(conn);
            assertEquals(javaStops, sqlStops.stream().collect(Collectors.toMap(LineStops::line, LineStops::stops)));
            assertEquals(javaLongest, CityReport.longestLine(conn).map(LineLength::nodes).orElseThrow());
        }
    }

    @Test
    void noBusLineGivesNoLongestLine(@TempDir Path dir) throws SQLException {
        CityMap cross = TestMaps.cross();
        CityMap noLines = new CityMap(cross.width(), cross.height(), cross.nodes(), cross.edges(), List.of());
        try (Connection conn = saved(noLines, dir)) {
            assertEquals(List.of(), CityReport.stopsPerLine(conn));
            assertEquals(Optional.empty(), CityReport.longestLine(conn));
        }
    }

    private static Connection saved(CityMap map, Path dir) throws SQLException {
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("test.db"));
        MapStore.save(conn, map, "test");
        return conn;
    }
}
