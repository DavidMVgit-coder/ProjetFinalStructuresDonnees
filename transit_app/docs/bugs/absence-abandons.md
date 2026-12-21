# Q8 — Les clients arrêtent d'abandonner après un certain moment

**Trouvé par** — Tomas Fournier (Tomas-Fournier) 
**Corrigé par** — Tomas Fournier (Tomas-Fournier) 
**Commit de la correction** — `bf6cfaf` (aussi commit de l'implémentation)

## Symptôme

Au début de la simulation, quelques clients abandonnent (0-2), puis ils n'abandonnent plus et le nombre d'abandons demeure statique.

## Étapes pour reproduire

1. Supprimer les lignes 161 à 165 du fichier `engine/Snapshot`.
2. Lancer la simulation.

## Résultat attendu / obtenu

**Attendu** — Les clients abandonnent après un certain temps à travers la simulation.

**Obtenu** — Les clients n'abandonnent plus un peu après le début de la simulation

## Recherche

J'ai relu les consignes de la question et j'ai remarqué que, dans la section *pièges*, les clients devait quitter la file de priorité lorsqu'ils devaient monter.

## Cause

Les clients qui n'étaient plus en attente restaient dans la file de priorité et, lorsqu'un d'eux atteint la fin, la file ne peut pas le retirer, parce qu'il n'est pas en attente, ce qui fait que liste ne peut plus mettre à jour les abandons.

## Correction

Dans la boucle de mise à jour des abandons dans `engine/Snapshot`, avant la vérification de l'abandon, j'ai ajouté une condition pour que, si le client n'est plus en attente, il est retirer de la liste et la boucle continu. 

## Test de non-régression

*absent*