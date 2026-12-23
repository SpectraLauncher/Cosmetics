# Tworzenie particles w Spectra

Najwygodniej projektować efekt w **[Snowstorm](https://snowstorm.app/)**.
Blockbench służy do modelu 3D i może posłużyć do narysowania tekstury PNG.
Sam efekt cząsteczkowy opisuje plik Bedrock `*.particle.json`: gdzie i jak
często powstają drobinki, jak długo żyją, jak się poruszają i wyglądają.
Nie trzeba tworzyć modelu ani animacji Blockbench, żeby uzyskać samą aurę.

## Gotowe przykłady: aura i ślad

W launcherze **0.5.2** otwórz **Skórki → Kosmetyki → Particles** i wybierz
**Gwiezdna aura** albo **Gwiezdny ślad**. Opcja **Nic** wyłącza efekt.
Nie musisz kopiować plików, żeby używać tych dwóch wbudowanych kosmetyków.
Wybór jest zapisywany i przekazywany do obsługiwanych instancji; podczas gry
mod przeładuje go automatycznie. Możesz łączyć efekt z kosmetykami innych kategorii.

Ich ID to `stardust_aura` oraz `stardust_trail`. Przy edycji własnej kopii
utwórz folder `config/spectra-cosmetics/stardust_aura/` lub `stardust_trail/`
i umieść w nim `particle.json` oraz `particle.png`. Zaznacz odpowiednią pozycję
w launcherze. Prywatne zmiany plików pozostają lokalne.

Źródłowe przykłady w repozytorium:

- `template/particles/wisp/`: aura podążająca za graczem.
- `template/particles-trail/wisp/`: ślad, którego drobinki zostają w miejscu świata.

Każdy przykład zawiera dwa własne pliki:

| Plik | Przeznaczenie |
| --- | --- |
| `particle.json` | Efekt Bedrock 1.10.0, otwierany w Snowstorm. |
| `particle.png` | Przezroczysta tekstura białej gwiazdki 32 × 32. Kolor nadaje efekt. |

Aura emituje 24 fioletowe gwiazdki na sekundę wokół tułowia. Rosną,
unoszą się, obracają i zanikają po około 0,9–1,5 s. Ślad emituje gwiazdki
niżej, bez prędkości i przyspieszenia; pozostają w miejscu urodzenia przez
około 2,2–2,8 s, gdy gracz idzie dalej. Oba efekty są widoczne w ciemności.
Od wersji **0.5.2 Wisp nie dodaje własnych particles**. Wybór „Nic” usuwa
drobinki również wtedy, gdy Wisp pozostaje założony. Aura i ślad pochodzą
wyłącznie z wybranej pozycji w kategorii Particles.

W ZIP-ie `Spectra-Particles-przyklady-0.5.1.zip` są gotowe foldery
`AURA/stardust_aura` i `SLAD/stardust_trail`. Żeby edytować efekt:

1. W garderobie launchera 0.5.1 wybierz aurę lub ślad i uruchom instancję.
2. Otwórz folder gry tej instancji, a w nim `config`.
   Jeśli widzisz podfolder `.minecraft`, najpierw wejdź do niego.
3. Skopiuj wybrany folder z ZIP-a do `config/spectra-cosmetics/`, np.
   `config/spectra-cosmetics/stardust_aura/`.
   W tym folderze mają być tylko `particle.json` i `particle.png`.
   Nazwa folderu musi odpowiadać zaznaczonemu kosmetykowi. Pliki w repozytorium
   z folderu `template/particles/wisp/` można skopiować pod nazwą `stardust_aura`,
   a `template/particles-trail/wisp/` pod nazwą `stardust_trail`.
4. Włącz widok trzeciej osoby. Zapis pliku przeładuje efekt w grze po około
   sekundzie. Przy przeładowaniu poprzednie drobinki są usuwane.
5. Jeśli efekt nie pojawia się, sprawdź komunikat `[Cosmetics]` na czacie i
   `logs/latest.log`. Mod podaje nazwę nieobsługiwanej opcji lub brakującego pliku.

Nie trzeba ręcznie zmieniać `wear`, jeśli efekt jest zaznaczony w launcherze.
Do prób z inną własną nazwą folderu można dopisać jej ID do `wear` w
`config/spectra-cosmetics.json` podczas gry. Zachowaj pozostałe pola tego pliku,
w tym `network`. Nowe własne ID nie jest jeszcze pozycją katalogu launchera.

## Edycja w Snowstorm

1. Wejdź na [snowstorm.app](https://snowstorm.app/).
2. W menu **File** zaimportuj przykładowy `particle.json`.
3. W sekcji **Texture** wczytaj osobno `particle.png`.
4. Zmieniaj wartości w panelach i oglądaj podgląd. Zakładka **Code** pokazuje JSON.
5. Wyeksportuj plik przez **File**. Jeśli ma nazwę `nazwa.particle.json`, możesz
   pozostawić tę nazwę w folderze kosmetyku, usuwając starszy `particle.json`.
   Najprościej zapisywać zawsze jako `particle.json`, żeby mieć jeden plik efektu.
6. Teksturę zapisz jako `particle.png`. Spectra ładuje ją z tego samego folderu.
   Pole `description.basic_render_parameters.texture` jest identyfikatorem dla
   edytora/Bedrocka; w Spectra nie pobiera plików z sieci ani z innej lokalizacji.
7. Skopiuj oba pliki do folderu kosmetyku w instancji i obejrzyj efekt w grze.

Podgląd Snowstorm obsługuje więcej możliwości niż pierwsza wersja silnika Spectra.
Przy tworzeniu nowego pliku wybierz poniższe obsługiwane opcje. Import przykładu
jest najprostszym sposobem uzyskania zgodnej konfiguracji.

## Co zmieniać w przykładzie

| Zmienna / opcja | Efekt zmiany |
| --- | --- |
| `emitter_rate_steady.spawn_rate` | Liczba nowych drobinek na sekundę. |
| `emitter_rate_steady.max_particles` | Maksymalna liczba żywych drobinek emitera. |
| `emitter_shape_sphere.radius` | Promień aury w blokach. |
| `emitter_shape_sphere.offset` | Położenie emitera od stóp gracza; Y = wysokość. |
| `particle_lifetime_expression.max_lifetime` | Czas życia drobinki w sekundach. |
| `particle_initial_speed` | Początkowa prędkość w blokach na sekundę. |
| `particle_motion_dynamic.linear_acceleration` | Przyspieszenie; dodatnie Y unosi, ujemne opuszcza. |
| `particle_initial_spin.rotation_rate` | Obrót w stopniach na sekundę. |
| `particle_appearance_billboard.size` | Dwa półwymiary obrazka w blokach: 0,075 daje bok 0,15 bloku. |
| `particle_appearance_tinting.color` | `[R,G,B,A]`, wartości od 0 do 1. |

Przykład: złote iskry zamiast fioletowych:

```json
"minecraft:particle_appearance_tinting": {
  "color": [1, 0.75, 0.2, "math.clamp(1-variable.particle_age/variable.particle_lifetime,0,1)"]
}
```

Przykład: śnieg unoszący się wokół gracza — zacznij od aury, zmień kolor na biały,
`direction` na `[0,-1,0]`, prędkość na `0.25`, usuń dodatnie przyspieszenie Y
i narysuj płatek zamiast gwiazdki.

## Aura a cząsteczki pozostające w świecie

Te dwa zachowania przełącza `minecraft:emitter_local_space`:

```json
"minecraft:emitter_local_space": { "position": true, "rotation": true }
```

To aura. W Snowstorm włącz lokalną pozycję i rotację emitera: już istniejące
drobinki przemieszczają się razem z graczem.

```json
"minecraft:emitter_local_space": { "position": false, "rotation": false }
```

To przestrzeń świata. W Snowstorm wyłącz lokalną pozycję i rotację. Można też
pominąć cały komponent, bo domyślne wartości są false. Nowe drobinki powstają
przy aktualnej pozycji gracza; poprzednie zostają tam, gdzie powstały. Żeby były
nieruchome, ustaw `particle_initial_speed` na 0 i `linear_acceleration` na
`[0,0,0]`. Ich zanikanie nadal kontrolują czas życia, rozmiar i alpha koloru.
Teleport o ponad 32 bloki czyści dotychczasowy ślad.

## Obsługiwany zakres 0.5

- Format Bedrock `1.10.0`; materiał `particles_blend` albo `particles_alpha`.
  Oba używają w Spectra przezroczystego, nieoświetlanego przebiegu renderowania.
- `emitter_local_space`: **position=true, rotation=true** dla aury albo
  **position=false, rotation=false** dla przestrzeni świata. `velocity=false`.
  Mieszane tryby lokalnej pozycji/rotacji i dziedziczenie prędkości wymagają rozszerzenia.
- Emisja `emitter_rate_steady` albo `emitter_rate_instant`.
- Czas emitera `emitter_lifetime_looping` albo `emitter_lifetime_once`.
- Kształt `point`, `sphere`, `box` lub poziomy `disc` z normalną Y.
  Dla sfery i dysku działa `surface_only`; pudełko obsługuje wypełnienie.
- `particle_lifetime_expression.max_lifetime`, początkowa prędkość skalarna,
  początkowy obrót i `rotation_rate`, ruch dynamiczny z przyspieszeniem i oporem.
- Billboard `rotate_xyz`, rozmiar, stałe UV i prosty flipbook spritesheetu:
  `base_UV`, `size_UV`, `step_UV`, `frames_per_second`, `max_frame`,
  `stretch_to_lifetime`, `loop`. Pola flipbooka są stałymi liczbami.
- Kolor jako cztery liczby/wyrażenia RGBA; na razie bez obiektu gradientu.
- Molang: dotychczasowe operatory i `math.*`, dodatkowo `math.random(min,max)`,
  `variable.particle_age`, `particle_lifetime`, `particle_random_1..4`,
  `emitter_age`, `emitter_lifetime`, `emitter_random_1..4`. Działa skrót `v.`.

`particle_random_1..4` zachowują wartość przez całe życie drobinki. Korzystaj z
nich do wylosowania trwałego rozmiaru/koloru. `math.random` losuje przy każdym
obliczeniu; użyty bezpośrednio w rozmiarze może powodować migotanie.

Pierwszy silnik obsługuje emitery przy korzeniu gracza. Kolizje z blokami,
krzywe, skrypty przypisań Molang, eventy i dźwięki, lokatory kości, wyzwalanie
emiterów z osi czasu animacji wymagają dalszego rozszerzenia.
Nieobsługiwany komponent powoduje czytelny błąd importu.

Limity wykonania: 128 żywych drobinek na emiter, 64 nowych/s przy emisji stałej,
10 s życia drobinki, półrozmiar do 0,5 bloku, tekstura do 256 × 256 i flipbook
do 128 klatek. Wartości ruchu/obszaru są ograniczone; symulacja działa na tickach,
a renderowanie interpoluje pozycje. Niewidzialni gracze i spectatorzy nie emitują
drobinek. Zwykłe renderowanie gracza ukrywa własne kosmetyki w pierwszej osobie.

## Dodanie particles do modelu Blockbench

W folderze z `geometry.json`, `texture.png` i opcjonalną animacją dopisz
`particle.json` oraz **osobny** `particle.png`. Wtedy rysowane są jednocześnie
model i efekt. Do samej aury wystarczą dwa pliki particles.

## Widoczność dla innych graczy

Samodzielne `stardust_aura` oraz `stardust_trail` są w katalogu od wersji 0.5.1.
Obserwator potrzebuje tej wersji moda i aktywnej usługi kosmetyków. Starsze
klienty nie znają tych ID. API musi zawierać rozszerzony katalog (commit `2e5d552`).

Wbudowany Wisp ze śladem zobaczą inni użytkownicy wersji 0.5 mający aktywną usługę
kosmetyków; nadal synchronizowane jest ID `wisp`. Prywatne zmiany w lokalnym
folderze i własne nowe ID służą do projektowania i nie są wysyłane innym.
Udostępnienie nowego efektu wymaga dodania go do wspólnego katalogu/dystrybucji.

## Źródła i rozróżnienie silników

[Dokumentacja Minecraft](https://learn.microsoft.com/en-us/minecraft/creator/documents/particleeffects?view=minecraft-bedrock-stable)
opisuje pliki, jednostki i pracę w Snowstorm. [Kod i strona Snowstorm](https://github.com/JannisX11/snowstorm)
potwierdzają przeznaczenie edytora. Opisane wyżej ograniczenia dotyczą
implementacji Spectra, nie edytora.
