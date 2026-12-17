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

## 3.4 Complexité de `ShortestPath.find`

Soit V nœuds et E pas. Chaque pas peut ajouter une entrée dans la `PriorityQueue`, donc la file
contient au plus V + E entrées. Chaque `add` et chaque `poll` coûtent O(log(V + E)). Le temps total est
donc O((V + E) log V), car log E ≤ 2 log V. La mémoire est O(V + E) : les `HashMap` `cost` et `previous`, plus la file,
qui garde aussi les entrées périmées. La recherche s'arrête dès la première cible : en pratique,
elle explore souvent moins que tout le graphe.

## 6.1 Pourquoi `compteur++` perd des mises à jour

`compteur++` n'est pas une seule opération, mais trois étapes : **lire** la valeur, **ajouter 1**,
**écrire** le résultat. Avec deux threads et `compteur = 5` : A lit 5, B lit 5, A écrit 6, B écrit 6.
Il y a eu deux incréments, mais le compteur vaut 6 au lieu de 7 : l'incrément de A est perdu.
Rien n'empêche un autre thread de passer entre la lecture et l'écriture. C'est pourquoi `Metrics`
utilise des `LongAdder`, dont l'incrément est atomique.

## 9.4 Aucun accès à SQLite pendant la simulation

SQLite n'est utilisée qu'au démarrage, dans `Main` : `MapStore.loadOrGenerate` charge la ville
en mémoire dans une `CityMap` immuable, puis `CityReport.print` fait les statistiques (Q9).
Ensuite, le moteur ne lit que la `CityMap`. Un accès disque coûte des millisecondes, alors qu'un
tick doit durer moins de 50 ms (20 ticks/s), et les clients sont évalués en parallèle sur plusieurs
threads. Lire la base à chaque voisin ou à chaque trajet ralentirait tout et demanderait de gérer
des connexions partagées entre threads. Comme la ville ne change pas pendant la simulation, la RAM
suffit : « SQLite pour le froid, la RAM pour le chaud ».
