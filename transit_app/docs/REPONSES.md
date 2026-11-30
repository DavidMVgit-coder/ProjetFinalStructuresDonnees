# Réponses écrites

## Q1. La plus longue attente — *concurrence : `AtomicLong`*

**Membre :** David Martinez

**Code :** `metrics/Metrics` (`// FAIT Q1`), `engine/Snapshot`, `ui/StudentPanel`,
test dans `metrics/MetricsRaceTest`.

### Réponse

Le record est gardé dans un `AtomicLong longestWaitTicks`. Chaque montée, en bus ou en Uber, appelle
`recordBoarding`, qui fait `longestWaitTicks.accumulateAndGet(waitTicks, Math::max)`. Avec un simple
`long`, deux threads perdent le record ainsi : le record vaut 10 ; A (attente 50) et B (attente 30)
lisent 10 en même temps ; A voit 50 > 10 et écrit 50 ; B voit 30 > 10 et écrit 30 par-dessus.
Le record redescend à 30 et le 50 est perdu. `accumulateAndGet` est une boucle de `compareAndSet`,
comme `Bus.tryBoard` : il lit le record, calcule `max(record, attente)`, puis n'écrit que si le record
n'a pas changé depuis la lecture. Sinon, il relit et recommence. Lire, comparer et écrire forment
donc une seule étape atomique, sans `synchronized`. Un `LongAdder` ne convient pas : il ne sait
qu'additionner, et il répartit sa valeur sur plusieurs cellules. Il n'a donc pas une valeur unique
à comparer et à remplacer. **Complexité :** O(1) en mémoire (un seul `long`) et O(1) en temps par
montée. Sous forte concurrence, un thread peut refaire quelques essais, mais à chaque échec un autre
thread a réussi, donc le calcul avance toujours (pas de blocage).
**Alternative :** `synchronized` serait correct, mais il bloquerait tous les threads clients à chaque
montée. `LongAccumulator(Math::max, 0)` marcherait aussi et serait plus rapide sous très forte
contention, mais `AtomicLong` suffit ici et `get()` lit directement la valeur exacte.

### Test (`MetricsRaceTest`)

- **`theLongestWaitIsNeverLost`** : 8 threads enregistrent des attentes croissantes en même temps,
  dont une seule vaut 999 999. Sur 100 rondes, le record vaut exactement 999 999 à chaque fois.
  Le test échoue avec le piège `if (wait > record.get()) record.set(wait)`.
- **`theLongestWaitStartsAtZeroAndNeverGoesDown`** (cas limite) : le record vaut 0 avant la
  première montée et ne redescend pas après des attentes plus petites (5 min, puis 1, puis 0).
