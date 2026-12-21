# Q15 — Intersections trop proches dans le damier

**Trouvé par** — David Martinez  
**Corrigé par** — David Martinez  
**Commit de la correction** — `f3e4904`

## Symptôme

`MapGeneratorTest.intersectionsRespectMinimumSpacing` échoue, seulement en mode damier.

## Étapes pour reproduire

1. Exiger un minimum de `intersectionSpacing()` pour les deux modes.
2. Lancer le test.

## Résultat attendu / obtenu

**Attendu** — Le test passe pour les deux villes.

**Obtenu** — Il échoue pour le damier.

## Recherche

Un point d’arrêt sur la comparaison montre deux voisines un peu sous l’intervalle minimal.

## Cause

`RoadLayout` décale chaque intersection du damier d’au plus `GRID_JITTER` (8 px). Deux voisines
peuvent donc se rapprocher de 16 px. Le test demandait trop.

## Correction

En damier, le minimum devient `intersectionSpacing() - 2 * GRID_JITTER` (ligne 67). Le décalage
reste bien sous la moitié de l’intervalle : les routes ne se croisent toujours pas.

## Test de non-régression

`MapGeneratorTest.intersectionsRespectMinimumSpacing`, paramétré `ORGANIC` / `GRID`, passe pour les deux.
