# Q11 — Le bas du journal est coupé

**Trouvé par** — Michael (2591398-MichMV) avec l’aide de Codex  
**Corrigé par** — Michael (2591398-MichMV) avec l’aide de Codex  
**Commit de la correction** — `29c268e`

## Symptôme

Même en faisant défiler le tableau de bord jusqu’en bas, on ne pouvait pas lire le dernier message du journal en entier.

## Étapes pour reproduire

1. Dans une copie du projet avec le journal de la Q11, utiliser la version de `DashboardPanel.java` qui précède le commit `29c268e`.
2. Afficher les clients en attente de 10 lignes de bus et les 10 derniers événements dans un panneau de défilement de 320 × 650 pixels.
3. Faire défiler le panneau jusqu’en bas et vérifier le dernier message sous « Derniers événements ».

Le test reproduit ces étapes avec des données fixes, sans attendre une heure précise dans la simulation.

## Résultat attendu / obtenu

**Attendu** — Les 10 événements doivent être lisibles en faisant défiler le panneau.

**Obtenu** — Le défilement s’arrêtait avant la fin du dernier message.

## Recherche

Un premier contrôle après 2 000 ticks a confirmé que les 10 événements du `Snapshot` étaient présents dans `StudentPanel`, dans le bon ordre. Le bas du dernier message se trouvait à 998 pixels du haut du tableau de bord, alors que le défilement s’arrêtait à 900 pixels.

## Cause

Le constructeur de `DashboardPanel` fixait la hauteur préférée à 900 pixels avec `setPreferredSize()`. Les lignes de clients en attente et le journal pouvaient dépasser cette hauteur. La barre de défilement ne permettait donc pas d’atteindre tout le contenu.

## Correction

`DashboardPanel.getPreferredSize()` conserve une hauteur minimale de 900 pixels et utilise la hauteur calculée par Swing si le contenu demande plus de place.

## Test de non-régression

Le test [`DashboardPanelTest.scrollingToTheBottomShowsTheEntireLastEvent`](../../src/test/java/com/transit/ui/DashboardPanelTest.java) vérifie que le dernier message garde toute sa hauteur et se trouve entièrement dans la zone visible après le défilement.

Ce test JUnit reprend le contrôle initial. Il a été ajouté après la correction et vérifié sur les deux versions. Il échoue avec la hauteur fixe et réussit avec la hauteur ajustée au contenu.
