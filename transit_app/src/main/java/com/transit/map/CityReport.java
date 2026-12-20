package com.transit.map;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Statistiques des lignes de bus calculées en SQL sur la base écrite par {@link MapStore}.
 * Les comptes, les tris et la limite sont faits par SQLite : Java ne fait que lire le résultat.
 */
public final class CityReport {

    /** Nombre d'arrêts (nœuds {@code INTERSECTION}) d'une ligne. */
    public record LineStops(int line, int stops) {
    }

    /** Longueur d'une ligne, en nombre de nœuds parcourus. */
    public record LineLength(int line, int nodes) {
    }

    /** Un arrêt est une intersection : il faut la table {@code nodes} pour connaître le type du nœud. */
    private static final String STOPS_PER_LINE = """
            SELECT bln.line, COUNT(*) AS stops
            FROM bus_line_nodes bln JOIN nodes n ON n.id = bln.node
            WHERE n.type = 'INTERSECTION'
            GROUP BY bln.line
            ORDER BY stops DESC""";

    private static final String LONGEST_LINE = """
            SELECT line, COUNT(*) AS nodes
            FROM bus_line_nodes
            GROUP BY line
            ORDER BY nodes DESC
            LIMIT 1""";

    private CityReport() {
    }

    /** Lit les deux statistiques dans {@code dbFile} et les affiche dans la console. */
    public static void print(Path dbFile) {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile)) {
            for (LineStops s : stopsPerLine(conn)) {
                System.out.printf("[SQL] Ligne %d : %d arrêts%n", s.line(), s.stops());
            }
            longestLine(conn).ifPresent(l ->
                    System.out.printf("[SQL] Ligne la plus longue : %d (%d nœuds)%n", l.line(), l.nodes()));
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot read city report from " + dbFile, e);
        }
    }

    /** @return chaque ligne et son nombre d'arrêts, de la plus desservie à la moins desservie */
    static List<LineStops> stopsPerLine(Connection conn) throws SQLException {
        List<LineStops> result = new ArrayList<>();
        try (PreparedStatement st = conn.prepareStatement(STOPS_PER_LINE);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                result.add(new LineStops(rs.getInt("line"), rs.getInt("stops")));
            }
        }
        return result;
    }

    /** @return la ligne qui a le plus de nœuds, ou rien s'il n'y a aucune ligne */
    static Optional<LineLength> longestLine(Connection conn) throws SQLException {
        try (PreparedStatement st = conn.prepareStatement(LONGEST_LINE);
             ResultSet rs = st.executeQuery()) {
            return rs.next() ? Optional.of(new LineLength(rs.getInt("line"), rs.getInt("nodes"))) : Optional.empty();
        }
    }
}
