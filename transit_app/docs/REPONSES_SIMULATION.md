# Expérimentation — Résultats et discussion

## Fiche d’expérience

On a relevé les résultats à 16 h, après 10 heures simulées à vitesse ×16 avec la graine 42. Les quatre premiers scénarios utilisent 5 Uber avec la stratégie `nearest`. Le dernier fonctionne sans Uber. Les chiffres viennent du `Snapshot` utilisé par le tableau de bord.

| Scénario | Heure simulée | En attente (bus / Uber) | Bus FULL | Attente moyenne | Trajet porte-à-porte | Prix moyen d’un trajet | Rythme du moteur en ×16 |
|---|---|---|---|---|---|---|---|
| `defaut` | 16 h | 31 / 1 | 0 | 26,7 min | 88,5 min | 6,39 $ | 320 ticks/s |
| `flotte-uber` | 16 h | 15 / 147 | 0 | 51,2 min | 120,1 min | 10,26 $ | 320 ticks/s |
| `ville-dense` | 16 h | 31 / 0 | 2 | 27,5 min | 89,0 min | 5,76 $ | 320 ticks/s |
| `grande-ville` | 16 h | 75 / 1 | 0 | 25,3 min | 98,6 min | 4,17 $ | 320 ticks/s |
| `grand-ville-pas-uber` | 16 h | 2 578 / 0 | 3 | 49,2 min | 171,6 min | 3,50 $ | 320 ticks/s |

Le moteur enregistre l’attente à chaque montée. Les 51,2 minutes de moyenne excluent donc l’attente en cours des 147 clients qui attendent encore un Uber à 16 h.

## Scénario `defaut`

**Les files se stabilisent-elles ?**

Oui, sur la période observée. Entre 10 h et 16 h, le nombre moyen de clients en attente d’un bus passe de 32 à 34 puis à 31 par tranche de deux heures. Pour les Uber, il passe de 4 à 7 puis à 3. Les files fluctuent sans augmenter de façon continue.

**Où les files se forment-elles et pourquoi ?**

À 16 h, 22 des 31 clients qui attendent un bus se trouvent à un arrêt de correspondance. Ces arrêts représentent seulement 13 des 51 arrêts de la ville. Plusieurs lignes y déposent des clients qui doivent attendre leur prochain bus. Entre 14 h et 16 h, la plus grande file moyenne se trouve à l’arrêt 55, partagé par les lignes 29 et 63.

## Scénario `flotte-uber`

**Combien d’Uber faut-il pour que la file cesse de grossir ?**

Avec 5 Uber et 60 % de clients hors réseau, la file passe de 81 clients en moyenne entre 10 h et 12 h à 134 entre 14 h et 16 h.

Pour estimer le seuil, on a testé de 10 à 16 Uber à 60 % et de 5 à 9 Uber à 30 %. Chaque essai couvre 6 000 ticks, de 6 h à 16 h. On considère que la file a cessé de grossir si la moyenne de 14 h à 16 h ne dépasse pas celle de 10 h à 12 h dans chacun des trois essais. Le tableau présente les moyennes des trois essais pour quelques tailles de flotte.

| Clients hors réseau | Uber | File moyenne de 10 h à 12 h | File moyenne de 14 h à 16 h |
|---|---:|---:|---:|
| 60 % | 10 | 40,9 | 56,2 |
| 60 % | 12 | 32,8 | 35,4 |
| 60 % | 13 | 27,1 | 21,6 |
| 60 % | 14 | 20,0 | 14,3 |
| 30 % | 8 | 10,1 | 10,3 |
| 30 % | 9 | 9,3 | 4,8 |

Le seuil observé est de **13 Uber** avec 60 % de clients hors réseau. Il dépend de la ville et de la période étudiée.

**Le seuil est-il proportionnel à la demande ?**

Pas exactement. En doublant la part de clients hors réseau de 30 % à 60 %, le seuil passe de 9 à 13 Uber. Quand les demandes sont nombreuses, un Uber libre a plus de chances de trouver un client tout près.

**Pourquoi un Uber passe-t-il du temps en route vers le client ?**

Après une course, l’Uber doit rejoindre le prochain client à vide. `Uber.claimNearestRequest()` choisit le client le plus proche à vol d’oiseau, mais la route peut imposer un détour. Avec 13 Uber et 60 % de clients hors réseau, les véhicules passent en moyenne 23 % de leur temps à aller chercher un client.

## Scénario `ville-dense`

**Combien de nœuds de plus ?** 1 178 nœuds contre 811 par défaut (+45 %), et 78 arrêts contre 51.

**Qu’est-ce qui change ?** Presque rien :
- Chargement : 296 ms contre 275 ms pour générer la carte, environ 5 ms pour la relire dans SQLite.
- Moteur : environ 0,12 ms par tick, loin des 3 ms permis à ×16 (320 ticks/s). Le rythme tient.
- Trajets : 89,0 min contre 91,4 min. Avec plus d’arrêts, les clients sont plus près d’une ligne.

La ville reste petite pour le CPU : le coût d’un tick dépend surtout du nombre de clients et de véhicules, pas du nombre de nœuds.

## Scénario `grande-ville`

**La ville est-elle « bien desservie » ?** Non, malgré les places. Les bus sont occupés à 8 % en moyenne
(de 10 h à 16 h), mais 75 clients attendent un bus à 16 h et le trajet porte-à-porte dure 98,6 min.
Avec 2 bus par ligne, le problème est la **fréquence**, pas la capacité.

**Comment le mesurer ?** Par l’attente moyenne et la durée porte-à-porte, pas par le nombre de places. On peut y ajouter le taux d’occupation des bus.

## Scénario personnalisé `grand-ville-pas-uber`

**Comment changent l’attente et les files par rapport à `grande-ville` ?**

L’attente moyenne passe de 25,3 à 49,2 minutes. À 16 h, 2 578 clients attendent un bus contre 75 dans `grande-ville`. À l’arrêt 224 seulement, on compte 200 personnes.

On ne peut pas expliquer cet écart par la seule absence d’Uber. La ville est aussi plus grande et la demande est multipliée par 10, alors que le nombre de lignes passe de 8 à 20.

## Limite du modèle — Absence de marche à pied

Dans `CustomerSpawner.offNetworkTrip()`, un client hors réseau prend un Uber pour tout le trajet, même si un arrêt est à deux minutes à pied. Le modèle peut donc surestimer le nombre d’Uber nécessaires. On pourrait permettre au client de marcher jusqu’à un arrêt proche et comparer le temps total à pied et en bus avec celui du trajet en Uber.

## Limite du modèle — Absence de circulation

Dans `Movement.step()`, un véhicule met toujours une minute à parcourir un tronçon. On risque donc de sous-estimer la durée des trajets à l’heure de pointe. On pourrait ralentir les véhicules sur les tronçons les plus fréquentés.

## Limite du modèle — Itinéraire fixe

Quand un bus est plein, le client attend le prochain bus de la même ligne. Les files peuvent donc être plus longues qu’en réalité. On pourrait proposer un autre itinéraire après le passage d’un bus plein.
