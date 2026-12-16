# Réponses aux questions d'exploration

## 3.2 Entrées périmées dans `ShortestPath.find`

Quand on trouve un chemin moins cher vers un nœud déjà dans la file, on ajoute une **nouvelle**
entrée sans retirer l'ancienne. L'ancienne est alors périmée : son coût est plus grand que celui de
`cost.get(node)`. On l'ignore quand elle sort (`head.cost() > cost.get(...)` → `continue`).
Une `PriorityQueue` n'a pas d'opération pour baisser une priorité. `remove(objet)` coûte O(n), alors
qu'ignorer une entrée en sortant coûte O(1). Le prix à payer : la file peut contenir plusieurs entrées
pour un même nœud.

## 4.4 Les tarifs en cents dans un `long`

Un `double` ne représente pas exactement la plupart des montants décimaux (0,10 $, 0,60 $…). Les
erreurs d'arrondi s'additionnent : en Java, additionner `0.1` dix fois donne `0.9999999999999999`
et non `1.0`. Les revenus, qui cumulent des milliers de courses, finiraient faux, et une égalité
comme `total == 1.0` échouerait. En cents dans un `long`, chaque addition est exacte. On arrondit
une seule fois, à la conversion (`Fares.cents` et `uberRideCents`, avec `Math.round`).

## 9.3 Régénération de `transit.db`

`MapStore.loadOrGenerate` calcule une **empreinte** : `"v" + SCHEMA_VERSION + " seed=" + seed + " " + city`
(le `toString` du record `Settings.City`). Elle est comparée à celle qui est rangée dans la table
`meta`. Si elles diffèrent, la carte est régénérée et réenregistrée. C'est le cas si le fichier
n'existe pas, s'il n'a pas de table `meta`, ou si la version du schéma, la graine ou une clé `city.*`
a changé. Sinon, la carte est seulement lue dans la base.
