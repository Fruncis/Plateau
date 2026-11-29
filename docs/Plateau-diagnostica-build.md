# Plateau: diagnostica della build

Data: 26 novembre 2026
Progetto analizzato: `Plateau.zip` (app Android, Kotlin 2.0.20, AGP 8.7.2, Gradle 8.9, Hilt 2.53, Room 2.8.5, KSP 2.0.20-1.0.25)

## 1. Sintesi

Non avevo il messaggio d'errore della build e nell'ambiente di analisi non è disponibile l'Android SDK, quindi **non ho potuto compilare**. La diagnosi si basa su due fonti: la lettura del codice e le tracce lasciate nella cartella `app/build/` dalle build precedenti.

Conclusione: la causa più probabile è che **il codice Kotlin non compila**. Ho trovato 7 errori di compilazione e 1 errore che si manifesterà a runtime (avvio dell'app) appena la build passa. Quattro errori sono confermati dalle tracce di build, gli altri sono verificati leggendo il codice e le API.

Parte positiva: la fase **KSP/Room è andata a buon fine** (sono stati generati tutti i `*Dao_Impl` e `PlateauDatabase_Impl`), quindi entità, DAO e schema del database sono corretti.

## 2. Tabella riassuntiva

| # | Fase | Certezza | File | Problema |
|---|---|---|---|---|
| 1 | Compilazione | Confermato dagli stub | `di/DatabaseModule.kt`, `di/DataStoreModule.kt`, `di/RepositoryModule.kt` | Import di `dagger.hilt.android.scopes.Singleton`, che non esiste |
| 2 | Compilazione | Alta (lettura del codice) | stessi 3 moduli | `@InstallIn(SingletonComponent::class.java)`: serve `::class` |
| 3 | Compilazione | Confermato dagli stub | `di/DataStoreModule.kt` | Tipo `PreferencesDataStore` inesistente e uso errato di `preferencesDataStore` |
| 4 | Compilazione | Confermato dagli stub | `ui/home/HomeViewModel.kt` (riga 24), `ui/home/HomeScreen.kt` (riga 125) | `PlanDetail.PlanDayWithExercises` non esiste: la classe è top-level |
| 5 | Compilazione | Confermato dagli stub | `ui/progress/ProgressViewModel.kt` | Il file non contiene la classe `ProgressViewModel` |
| 6 | Compilazione | Alta | `ui/home/HomeViewModel.kt`, `ui/home/HomeScreen.kt` | Mancano `import ...flow.stateIn` e `import ...runtime.getValue` |
| 7 | Compilazione | Alta | `data/local/converter/Converters.kt` | Usa API inesistenti in kotlinx-datetime e un tipo non serializzabile |
| 8 | Runtime | Alta | `MainActivity.kt` | Manca `@AndroidEntryPoint`: crash all'avvio con `hiltViewModel()` |

Nota: gli errori compaiono di solito tutti insieme in `compileDebugKotlin` (come "Unresolved reference" o "Type mismatch") e Gradle riassume con "Compilation error. See log for more details".

## 3. Evidenze dalla cartella `app/build/`

La cartella `build/` contiene i risultati di build eseguite dall'utente (file con orario fino alle 04:27 del 26/11/2026).

**3.1 KSP/Room: riuscito.** In `app/build/generated/ksp/debug/kotlin/` ci sono `PlateauDatabase_Impl.kt` e un `*Dao_Impl.kt` per ognuno dei 12 DAO. Room ha quindi validato entità, query e type converter a livello di firma.

**3.2 kapt: stub con tipi non risolti.** In `app/build/tmp/kapt3/stubs/debug/` kapt ha scritto `error/NonExistentClass.java`, segno che alcuni tipi non sono stati risolti. I file coinvolti sono:

| File stub | Tipo non risolto |
|---|---|
| `di/DatabaseModule.java`, `di/RepositoryModule.java` (7 metodi), `di/DataStoreModule.java` | l'annotazione `@Singleton` su ogni `@Provides` |
| `di/DataStoreModule.java` | il tipo di ritorno di `provideDataStore` |
| `ui/home/HomeViewModel.java` | il tipo di ritorno di `getTodaysWorkout` |
| `ui/home/HomeScreenKt.java` | il parametro `workout` di `ActiveWorkoutCard` |
| `ui/progress/ProgressScreenKt.java` | il parametro `viewModel` di `ProgressScreen` |

Gli stub sono del 04:18, mentre i file `di/*.kt` sono stati modificati alle 04:27. Ho riletto i sorgenti attuali e i problemi sono ancora presenti.

**3.3 Hilt non è mai stato generato.** Non esistono classi `DaggerPlateau*`, `Hilt_*` o `*_HiltComponents*`. L'elaborazione Hilt (kapt) non è mai arrivata in fondo, coerente con gli errori sopra.

**3.4 kapt in modalità Kotlin 1.9.** I metadati degli stub riportano `mv = {1, 9, 0}`: con Kotlin 2.0.x, kapt ripiega sul compilatore 1.9. Non è un errore, ma conferma la miscela kapt + KSP.

**3.5 Possibili file generati obsoleti.** In `generated/ksp/debug/java/` ci sono factory Hilt (`*_Factory.java`, `*_HiltModules.java`, `PlateauApplication_GeneratedInjector.java`) generate quando Hilt girava ancora con KSP (nella cronologia git `hilt-compiler` era `ksp(...)`, ora è `kapt(...)`). Se coesistono con quelle di kapt possono causare "Duplicate class".

**3.6 Storia del progetto.** Il file `.superpowers/sdd/.../progress.md` dice che nelle fasi precedenti non c'era JDK né Gradle: il codice delle fasi 1-2 è stato scritto senza mai essere compilato. È la ragione per cui gli errori sono molti e di tipo "mai compilato".

## 4. Dettaglio degli errori e correzioni

### Errore 1: `Singleton` importato dal package sbagliato

File: `di/DatabaseModule.kt`, `di/DataStoreModule.kt`, `di/RepositoryModule.kt`.

```kotlin
// Sbagliato (la classe non esiste)
import dagger.hilt.android.scopes.Singleton

// Corretto
import javax.inject.Singleton
```

In `dagger.hilt.android.scopes` esistono `ActivityScoped`, `ViewModelScoped` e simili, ma non `Singleton`. Per lo stesso motivo conviene togliere `import javax.inject.Inject`, inutilizzato nei moduli.

### Errore 2: `::class.java` al posto di `::class` in `@InstallIn`

File: gli stessi tre moduli.

```kotlin
// Sbagliato: Class<...> invece di KClass<*>
@InstallIn(SingletonComponent::class.java)

// Corretto
@InstallIn(SingletonComponent::class)
```

### Errore 3: `DataStoreModule` usa API inesistenti

`androidx.datastore.preferences.PreferencesDataStore` non esiste, e `preferencesDataStore(...)` è una funzione che crea un delegato di proprietà, non un metodo di `Context`. Versione corretta del file:

```kotlin
package com.plateau.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "plateau_prefs")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.dataStore
}
```

Facoltativo: la dipendenza `datastore-preferences-rxjava3` in `app/build.gradle.kts` non serve e può essere rimossa.

### Errore 4: riferimento annidato a una classe top-level

In `domain/model/PlanDetail.kt` la classe `PlanDayWithExercises` è dichiarata a livello di file, non dentro `PlanDetail`. `PlanRepository` la importa correttamente, mentre Home no.

```kotlin
// HomeViewModel.kt, riga 24
import com.plateau.app.domain.model.PlanDayWithExercises
fun getTodaysWorkout(plan: PlanDetail?): PlanDayWithExercises? { ... }

// HomeScreen.kt, riga 125
import com.plateau.app.domain.model.PlanDayWithExercises
private fun ActiveWorkoutCard(workout: PlanDayWithExercises) { ... }
```

### Errore 5: `ProgressViewModel` non esiste

`ui/progress/ProgressViewModel.kt` contiene solo la funzione `completionPercent`, ma `ProgressScreen(viewModel: ProgressViewModel, ...)` e `MainActivity` (`hiltViewModel<ProgressViewModel>()`, riga 112) si aspettano un ViewModel. File corretto:

```kotlin
package com.plateau.app.ui.progress

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ProgressViewModel @Inject constructor() : ViewModel()

internal fun completionPercent(done: Int, planned: Int): Int? {
    if (planned <= 0) return null
    return ((done.coerceAtLeast(0) * 100.0) / planned).toInt().coerceIn(0, 100)
}
```

(Quando serviranno i dati, si inietta `ProgressRepository` nel costruttore.)

### Errore 6: import mancanti

```kotlin
// HomeViewModel.kt: usa .stateIn(...)
import kotlinx.coroutines.flow.stateIn

// HomeScreen.kt: usa "val activePlan by ...collectAsStateWithLifecycle()"
import androidx.compose.runtime.getValue
```

In `HomeViewModel` c'è anche `.map { it }`, che non fa nulla e può essere eliminato.

### Errore 7: `Converters.kt` usa API inesistenti

In kotlinx-datetime 0.6.1 non esistono `kotlinx.datetime.ZoneOffset` (righe 16 e 22 del file), `LocalDate.toEpochMilliseconds()`, `LocalDateTime.toEpochMilliseconds()` e `LocalDateTime.ofEpochMilliseconds(...)`, che sono API di `java.time` o di `Instant`. Inoltre `Map<String, Any>` non è serializzabile con kotlinx.serialization (non esiste un serializzatore per `Any`).

Ho verificato che **nessuna entità né DAO usa `LocalDate` o `Map<...>`**: i convertitori sono codice morto. Versione minima:

```kotlin
package com.plateau.app.data.local.converter

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json

class Converters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>?): String? = value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toStringList(value: String?): List<String>? = value?.let { json.decodeFromString<List<String>>(it) }
}
```

Con questo cambio servono solo gli import `kotlinx.serialization.json.Json` e `androidx.room.TypeConverter` (e `kotlinx.serialization.encodeToString` / `decodeFromString` se l'IDE li richiede).

### Errore 8 (runtime): manca `@AndroidEntryPoint`

`MainActivity` usa `hiltViewModel<...>()` ma non è annotata: l'app si chiude all'avvio.

```kotlin
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() { ... }
```

## 5. Configurazione Gradle

| Voce | Stato | Consiglio |
|---|---|---|
| kapt + KSP insieme (Hilt via kapt, Room via KSP) | Funziona, ma kapt passa al compilatore 1.9 | Spostare Hilt su KSP: `ksp("com.google.dagger:hilt-compiler:2.53")`; poi rimuovere il plugin `org.jetbrains.kotlin.kapt` e il blocco `ksp { arg("dagger.hilt.android.internal.projectType", "app") }` |
| `collectAsStateWithLifecycle` | Probabilmente arriva già in modo transitivo | Aggiungere esplicitamente `androidx.lifecycle:lifecycle-runtime-compose:$lifecycle_version` |
| `namespace` dichiarato due volte in `app/build.gradle.kts` | Innocuo | Tenerne uno solo |
| `package="com.plateau.app"` nel manifest | Solo un avviso (AGP usa `namespace`) | Rimuoverlo |
| `viewBinding = true` | Inutile in un'app Compose | Rimuoverlo |
| `kotlin-android` + Compose plugin 2.0.20, AGP 8.7.2, Gradle 8.9 | Combinazione compatibile | Nessuna azione (serve JDK 17 o superiore per Gradle) |
| Room 2.8.5 con KSP 2.0.20-1.0.25 | Ha generato il codice | Nessuna azione |

## 6. Osservazioni non bloccanti

- `RepositoryModule` fornisce con `@Provides` classi che hanno già un `@Inject constructor`. Non è un errore (il binding esplicito ha la precedenza), ma è ridondante: si può eliminare uno dei due.
- `PlateauDatabase.getInstance(...)` duplica `DatabaseModule.provideDatabase(...)`: con Hilt basta il modulo.
- `MainActivity` importa `Composable` due volte e racchiude `PlateauTheme` in un `MaterialTheme { }` superfluo (eredita già i valori correnti, quindi non cambia l'aspetto).
- **Font:** i tre file Inter hanno lo stesso checksum (MD5 `bff0f6e3...`) e i due Space Grotesk anche (`effdd4f9...`): è un font variabile copiato con nomi diversi, quindi Medium e SemiBold appariranno come Regular. Non è un errore di build. Per differenziare i pesi servono i file statici dei singoli pesi o le `FontVariation` del font variabile.

## 7. Ordine consigliato per applicare le correzioni

1. `./gradlew clean` (elimina i file generati obsoleti).
2. Correggere i tre moduli DI (errori 1, 2, 3).
3. Correggere `HomeViewModel`, `HomeScreen` e `ProgressViewModel` (errori 4, 5, 6).
4. Sostituire `Converters.kt` (errore 7).
5. Aggiungere `@AndroidEntryPoint` a `MainActivity` (errore 8).
6. Opzionale: spostare Hilt su KSP e aggiungere `lifecycle-runtime-compose`.
7. Rilanciare la build e correggere eventuali errori nei file non ancora letti riga per riga (`ImportParser.kt`, `DiscoverViewModel.kt`, `PhotoScreen.kt`, `ImportReviewViewModel.kt`).

## 8. Come confermare e cosa inviare se la build fallisce ancora

```bash
./gradlew clean
./gradlew :app:assembleDebug 2>&1 | grep -E "^e: |error:|FAILED|What went wrong" -A3
```

Inviare l'output completo (o le righe che iniziano con `e:`) e il comando che si è lanciato: da lì si individua l'errore esatto.

## 9. Limiti di questa diagnosi

- Non ho eseguito Gradle né compilato: mancano SDK Android e accesso ai repository Google.
- Gli errori 4, 5, 3 e 1 sono confermati dagli stub di kapt; gli errori 2, 6, 7, 8 derivano dalla lettura del codice e dalla conoscenza delle API (kotlinx-datetime 0.6.1, Hilt 2.53).
- Non ho letto riga per riga tutti i file Kotlin (soprattutto schermate, `ImportParser`, `PhotoScreen`, `ProgressScreen`): potrebbero emergere altri errori dopo la correzione di quelli elencati, perché il compilatore Kotlin riporta gli errori a ondate.
- L'errore effettivo che hai visto potrebbe essere uno di questi o un altro non elencato: l'output reale della build lo chiarisce.
