package com.transit.map;

import com.transit.model.Edge;
import com.transit.settings.Settings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Les intersections et les routes qui les relient, avant le découpage en tronçons.
 *
 * @param intersections positions des intersections ; l'indice d'une intersection est son identifiant
 * @param roads         routes non orientées entre indices d'intersections
 */
record RoadLayout(List<Point> intersections, List<Edge> roads) {

    /** Aucune intersection plus près que ça du bord de la carte. */
    static final double MARGIN = 150;
    /** Points tirés au hasard par l'échantillonneur ; assez pour remplir même la ville la plus dense permise. */
    static final int SAMPLING_ATTEMPTS = 30_000;
    /** Décalage maximal d'une intersection du damier, en pixels, dans chaque axe ; bien plus petit que l'intervalle (80 px au minimum). */
    static final double GRID_JITTER = 8;
    /** Part des routes du damier qu'on essaie de retirer (seulement si la ville reste d'un seul morceau). */
    static final double GRID_ROAD_REMOVAL_SHARE = 0.1;

    record Point(double x, double y) {
        double distanceTo(Point o) {
            return Math.hypot(x - o.x, y - o.y);
        }
    }

    // FAIT Q15 (★★★) : second mode de génération : une ville en damier (tableau 2D) — voir docs/QUESTIONS.md
    static RoadLayout generate(Settings.City city, Random rng) {
        if (Settings.City.GRID.equals(city.roadLayout())) {
            return grid(city, rng);
        }
        List<Point> intersections = sampleIntersections(city, rng);
        return new RoadLayout(intersections, gabrielGraph(intersections));
    }

    /**
     * Ville en damier : une intersection par case d'une grille {@code rangées × colonnes}, espacées de
     * {@code city.intersectionSpacing()} et centrées dans la zone utile. {@code index[r][c]} donne
     * l'identifiant de l'intersection (r, c), soit {@code r * colonnes + c}. Chaque intersection est
     * reliée à sa voisine de droite et à celle du dessous, puis quelques routes sont retirées au hasard.
     */
    static RoadLayout grid(Settings.City city, Random rng) {
        double spacing = city.intersectionSpacing();
        double usableWidth = city.width() - 2 * MARGIN, usableHeight = city.height() - 2 * MARGIN;
        int columns = (int) (usableWidth / spacing) + 1, rows = (int) (usableHeight / spacing) + 1;
        double left = MARGIN + (usableWidth - (columns - 1) * spacing) / 2;
        double top = MARGIN + (usableHeight - (rows - 1) * spacing) / 2;

        List<Point> intersections = new ArrayList<>();
        int[][] index = new int[rows][columns];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                index[r][c] = intersections.size();
                intersections.add(new Point(left + c * spacing + jitter(rng), top + r * spacing + jitter(rng)));
            }
        }

        List<Edge> roads = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                if (c + 1 < columns) {
                    roads.add(new Edge(index[r][c], index[r][c + 1]));
                }
                if (r + 1 < rows) {
                    roads.add(new Edge(index[r][c], index[r + 1][c]));
                }
            }
        }
        removeSomeRoads(roads, intersections.size(), rng);
        return new RoadLayout(intersections, roads);
    }

    private static double jitter(Random rng) {
        return (rng.nextDouble() * 2 - 1) * GRID_JITTER;
    }

    /** Retire au hasard jusqu'à {@link #GRID_ROAD_REMOVAL_SHARE} des routes, en remettant celles qui couperaient la ville en deux. */
    private static void removeSomeRoads(List<Edge> roads, int intersectionCount, Random rng) {
        List<Edge> candidates = new ArrayList<>(roads);
        Collections.shuffle(candidates, rng);
        int toRemove = (int) (roads.size() * GRID_ROAD_REMOVAL_SHARE);
        for (Edge road : candidates.subList(0, toRemove)) {
            roads.remove(road);
            if (!isConnected(roads, intersectionCount)) {
                roads.add(road);
            }
        }
    }

    /** Parcours en largeur depuis l'intersection 0 : la ville est d'un seul morceau si on les atteint toutes. */
    static boolean isConnected(List<Edge> roads, int intersectionCount) {
        List<List<Integer>> neighbors = new ArrayList<>();
        for (int i = 0; i < intersectionCount; i++) {
            neighbors.add(new ArrayList<>());
        }
        for (Edge road : roads) {
            neighbors.get(road.a()).add(road.b());
            neighbors.get(road.b()).add(road.a());
        }
        boolean[] seen = new boolean[intersectionCount];
        Deque<Integer> queue = new ArrayDeque<>(List.of(0));
        seen[0] = true;
        int reached = 1;
        while (!queue.isEmpty()) {
            for (int next : neighbors.get(queue.poll())) {
                if (!seen[next]) {
                    seen[next] = true;
                    reached++;
                    queue.add(next);
                }
            }
        }
        return reached == intersectionCount;
    }

    /**
     * Échantillonnage de Poisson par « lancer de fléchettes » : on garde un point au hasard seulement s'il est loin de tous les autres.
     */
    static List<Point> sampleIntersections(Settings.City city, Random rng) {
        List<Point> points = new ArrayList<>();
        double minX = MARGIN, maxX = city.width() - MARGIN;
        double minY = MARGIN, maxY = city.height() - MARGIN;
        for (int attempt = 0; attempt < SAMPLING_ATTEMPTS; attempt++) {
            Point candidate = new Point(minX + rng.nextDouble() * (maxX - minX), minY + rng.nextDouble() * (maxY - minY));
            if (points.stream().allMatch(p -> p.distanceTo(candidate) >= city.intersectionSpacing())) {
                points.add(candidate);
            }
        }
        return points;
    }

    /**
     * La route (i, j) existe si et seulement si aucun autre point n'est dans le cercle de diamètre [i, j].
     * Le résultat est planaire et contient l'arbre couvrant minimal, donc il est connexe.
     */
    static List<Edge> gabrielGraph(List<Point> points) {
        List<Edge> roads = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            for (int j = i + 1; j < points.size(); j++) {
                if (circleIsEmpty(points, i, j)) {
                    roads.add(new Edge(i, j));
                }
            }
        }
        return roads;
    }

    /** Test de Gabriel : aucun autre point dans le cercle de diamètre [i, j]. */
    private static boolean circleIsEmpty(List<Point> points, int i, int j) {
        Point p = points.get(i), q = points.get(j);
        Point center = new Point((p.x() + q.x()) / 2, (p.y() + q.y()) / 2);
        double radius = p.distanceTo(q) / 2;
        for (int k = 0; k < points.size(); k++) {
            if (k != i && k != j && points.get(k).distanceTo(center) < radius) {
                return false;
            }
        }
        return true;
    }
}
