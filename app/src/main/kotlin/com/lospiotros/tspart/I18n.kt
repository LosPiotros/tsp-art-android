package com.lospiotros.tspart

import java.util.Locale

/**
 * Interface language. The app is written in English; on a phone set to Polish every text goes
 * through tr(), which looks the English text up (the app's own table first, then the PC tool's
 * table from i18n.py). A missing translation shows the English text, so nothing ever breaks.
 * Settings, keys, file names and G-code are never translated.
 */
object I18n {
  val polish: Boolean get() = Locale.getDefault().language == "pl"
  @Volatile private var engine: Map<String, String> = emptyMap()

  fun setEngineTexts(m: Map<String, String>) { engine = m }

  fun tr(s: String): String {
    if (!polish || s.isEmpty()) return s
    return APP_PL[s] ?: engine[s] ?: s
  }
}

fun tr(s: String) = I18n.tr(s)

private val APP_PL = mapOf(
  // main screen
  "One photo.\nOne continuous line." to "Jedno zdjęcie.\nJedna ciągła linia.",
  "Pick a picture and TSP Unbroken turns it into a single unbroken line your pen plotter can draw." to
    "Wybierz zdjęcie, a TSP Unbroken zamieni je w jedną nieprzerwaną linię, którą narysuje Twój ploter.",
  "Choose a photo" to "Wybierz zdjęcie",
  "Getting ready..." to "Przygotowanie...",
  "Pick a photo." to "Wybierz zdjęcie.",
  "Opening the picture..." to "Otwieranie zdjęcia...",
  "Picture open:" to "Zdjęcie otwarte:",
  "Engine failed to start:" to "Silnik nie wystartował:",
  "New photo" to "Nowe zdjęcie",
  "My plotter" to "Mój ploter",
  "More" to "Więcej",
  "Open project..." to "Otwórz projekt...",
  "Save project..." to "Zapisz projekt...",
  "Presets..." to "Zapisane ustawienia...",
  "Presets" to "Zapisane ustawienia",
  "Preview" to "Podgląd",
  "Photo" to "Zdjęcie",
  "Photo." to "Zdjęcie.",
  "Drawing" to "Rysunek",
  "Paper" to "Papier",
  "Your drawing" to "Twój rysunek",
  "Ink on paper" to "Tusz na papierze",
  "Edit photo: crop, turn, remove background, tone" to "Edytuj zdjęcie: kadr, obrót, tło, ton",
  "Suggest for paper" to "Dobierz do papieru",
  "More options" to "Więcej opcji",
  "Fewer options" to "Mniej opcji",
  "Ready to plot" to "Gotowe do rysowania",
  "Plot time" to "Czas rysowania",
  "Line" to "Linia",
  "Size" to "Rozmiar",
  "Longest jump" to "Najdłuższy skok",
  "Dots" to "Kropki",
  "Long jumps" to "Długie skoki",
  "Starts at" to "Początek",
  "Ends at" to "Koniec",
  "Watch it plot · zoom in" to "Zobacz rysowanie · powiększ",
  "Outside the plotter's safe area, so no G-code can be saved." to
    "Poza bezpiecznym obszarem plotera, więc G-code nie zostanie zapisany.",
  "Generate drawing" to "Utwórz rysunek",
  "Redraw" to "Rysuj od nowa",
  "Share G-code" to "Udostępnij G-code",
  "Send" to "Wyślij",
  "Cancel" to "Anuluj",
  "Cancelling..." to "Anulowanie...",
  "Cancelled." to "Anulowano.",
  "Done in %.0f s." to "Gotowe w %.0f s.",
  "G-code saved:" to "Zapisano G-code:",
  "Your last drawing." to "Twój ostatni rysunek.",
  "Project open." to "Projekt otwarty.",
  "Project saved." to "Projekt zapisany.",
  "Preset saved:" to "Zapisano ustawienia:",
  "Preset:" to "Ustawienia:",
  "Use a number from %s to %s" to "Wpisz liczbę od %s do %s",
  "TSP Unbroken closed unexpectedly" to "TSP Unbroken nieoczekiwanie się zamknął",
  "Sorry about that. Your settings are kept. You can share the error report, for example with the developer, to help fix it." to
    "Przepraszamy. Ustawienia zostały zachowane. Możesz udostępnić raport błędu, np. autorowi, aby pomóc go naprawić.",
  "Share report" to "Udostępnij raport",
  "About" to "O aplikacji",
  "One photo, one continuous line, for your pen plotter." to "Jedno zdjęcie, jedna ciągła linia, dla Twojego plotera.",
  "Privacy" to "Prywatność",
  "Nothing leaves your phone: the app has no internet access, no account, no ads and no tracking. Photos, drawings and settings stay in the app until you share a file yourself." to
    "Nic nie opuszcza telefonu: aplikacja nie ma dostępu do internetu, kont, reklam ani śledzenia. Zdjęcia, rysunki i ustawienia zostają w aplikacji, dopóki sam nie udostępnisz pliku.",
  "Open-source software" to "Oprogramowanie open source",
  // presets
  "No presets yet. Save the current drawing settings under a name." to
    "Brak zapisanych ustawień. Zapisz obecne ustawienia rysunku pod nazwą.",
  "Use" to "Użyj",
  "Delete" to "Usuń",
  "Name" to "Nazwa",
  "Save current settings" to "Zapisz obecne ustawienia",
  "Back to the default settings" to "Przywróć ustawienia domyślne",
  "Close" to "Zamknij",
  "Done" to "Gotowe",
  // photo editor
  "Edit photo" to "Edycja zdjęcia",
  "Crop" to "Kadr",
  "Subject" to "Obiekt",
  "Keep" to "Zostaw",
  "Remove" to "Usuń",
  "Drag across the photo to choose the part to draw." to "Przeciągnij po zdjęciu, aby wybrać część do narysowania.",
  "Drag a box round the subject, then tap Remove background." to
    "Zaznacz ramką obiekt, potem dotknij Usuń tło.",
  "Paint over parts the cut-out lost." to "Zamaluj części, które wycięcie zgubiło.",
  "Paint over background the cut-out kept." to "Zamaluj tło, które wycięcie zostawiło.",
  "Turn left" to "Obróć w lewo",
  "Turn right" to "Obróć w prawo",
  "Mirror" to "Odbicie",
  "Show the whole photo (no crop)" to "Całe zdjęcie (bez kadru)",
  "Background" to "Tło",
  "Remove background" to "Usuń tło",
  "Find the subject again" to "Znajdź obiekt ponownie",
  "Finding the subject..." to "Szukanie obiektu...",
  "Background found." to "Tło usunięte.",
  "Use the cut-out" to "Użyj wycięcia",
  "Off draws the whole photo again." to "Wyłączone rysuje znów całe zdjęcie.",
  "Soft edge" to "Miękka krawędź",
  "Fade the cut-out edge instead of a hard line." to "Łagodne przejście zamiast ostrej krawędzi wycięcia.",
  "Clear brush strokes" to "Wyczyść pociągnięcia pędzla",
  "Tone" to "Ton",
  "Brightness" to "Jasność",
  "Lighter or darker before the dots are placed." to "Jaśniej lub ciemniej, zanim powstaną kropki.",
  "Contrast" to "Kontrast",
  "More or less difference between light and dark." to "Większa lub mniejsza różnica między jasnym a ciemnym.",
  "Sharpen" to "Wyostrzenie",
  "Crisper edges, eyes and hair." to "Wyraźniejsze krawędzie, oczy i włosy.",
  "Black point" to "Punkt czerni",
  "This much grey and darker becomes full black." to "Tyle szarości i ciemniej staje się pełną czernią.",
  "White point" to "Punkt bieli",
  "This much grey and lighter becomes paper white." to "Tyle szarości i jaśniej staje się bielą papieru.",
  "Reset tone" to "Przywróć ton",
  // plotter
  "These numbers describe your hanging pen plotter (polargraph). The app never saves G-code that leaves the safe area, so set them to match your machine." to
    "Te liczby opisują Twój wiszący ploter (polargraf). Aplikacja nigdy nie zapisze G-code wychodzącego poza bezpieczny obszar, więc ustaw je zgodnie ze swoją maszyną.",
  "Safe area" to "Bezpieczny obszar",
  "Home" to "Pozycja domowa",
  "Paper inside the safe area" to "Papier w bezpiecznym obszarze",
  "Paper outside the safe area" to "Papier poza bezpiecznym obszarem",
  "The paper is partly outside the safe area: drawings there will be refused." to
    "Papier wychodzi częściowo poza bezpieczny obszar: takie rysunki zostaną odrzucone.",
  "Reset plotter values to the defaults" to "Przywróć domyślne wartości plotera",
  // simulator
  "Watch it plot" to "Podgląd rysowania",
  "Play" to "Odtwórz",
  "Pause" to "Pauza",
  "Plot time." to "Czas rysowania.",
  "Drawing, %d percent plotted. Pinch to zoom." to "Rysunek, narysowano %d procent. Rozsuń palce, aby powiększyć.",
  "Pinch to zoom, double-tap to see the whole sheet. The time is the plotter's own estimate." to
    "Rozsuń palce, aby powiększyć, stuknij dwa razy, aby zobaczyć cały arkusz. Czas to szacunek plotera.",
  // engine fields not in the PC tool's table
  "More dots: finer drawing, longer plot." to "Więcej kropek: dokładniejszy rysunek, dłuższe rysowanie.",
  "Higher keeps light areas lighter." to "Wyżej: jasne miejsca zostają jaśniejsze.",
  "Areas lighter than this get no dots." to "Miejsca jaśniejsze od tego nie dostają kropek.",
  "Lower keeps texture in black areas." to "Niżej: zostaje faktura w czarnych miejscach.",
  "Detail boost" to "Wzmocnienie detali",
  "Brings out local detail (CLAHE)." to "Wydobywa lokalne detale (CLAHE).",
  "Pen width" to "Grubość pisaka",
  "Round the corners" to "Zaokrąglij narożniki",
  "Start the line" to "Początek linii",
  "End the line" to "Koniec linii",
  "Dot placement rounds" to "Rundy rozmieszczania kropek",
  "More rounds: evener dots, slower." to "Więcej rund: równiejsze kropki, wolniej.",
  "Letter" to "Letter",
  "Custom" to "Własny",
  "Orientation" to "Orientacja",
  "Custom width" to "Własna szerokość",
  "Custom height" to "Własna wysokość",
  "Margin" to "Margines",
  "Frame" to "Ramka",
  "Plain" to "Zwykła",
  "Double" to "Podwójna",
  "Wavy" to "Falista",
  "Meander" to "Meander",
  "Frame gap" to "Odstęp ramki",
  "Motor spacing ($28)" to "Rozstaw silników ($28)",
  "Distance between the two motor pulleys." to "Odległość między kołami pasowymi silników.",
  "Home below the motors ($29)" to "Pozycja domowa pod silnikami ($29)",
  "From the pulley line down to the pen at home." to "Od linii kół pasowych w dół do pisaka w pozycji domowej.",
  "Keep away from each side" to "Odstęp od każdego boku",
  "Machine X allowed from this to motor spacing minus this." to "Dozwolone X maszyny: od tej wartości do rozstawu silników minus ta wartość.",
  "Highest point (machine Y)" to "Najwyższy punkt (Y maszyny)",
  "Lowest point (machine Y)" to "Najniższy punkt (Y maszyny)",
  "Steep belts above (machine Y)" to "Strome pasy powyżej (Y maszyny)",
  "Warns when the drawing goes above this." to "Ostrzega, gdy rysunek sięga wyżej.",
  "G-code X of the paper centre (0 = midway between the motors)." to "X środka papieru w G-code (0 = w połowie między silnikami).",
  "G-code Y of the top edge (0 = home, negative is above home)." to "Y górnej krawędzi w G-code (0 = pozycja domowa, ujemne = wyżej).",
  "Drawing speed" to "Prędkość rysowania",
  "Speed in dark areas" to "Prędkość w ciemnych miejscach",
  "Same as the drawing speed = one speed everywhere." to "Tak samo jak prędkość rysowania = jedna prędkość wszędzie.",
  "Acceleration" to "Przyspieszenie",
  "For the plot time estimate." to "Do szacowania czasu rysowania.",
  "Junction deviation" to "Odchylenie na łączeniach",
  "Pause before drawing (M0)" to "Pauza przed rysowaniem (M0)",
  "Moves to the start, then waits so you can lower the pen." to "Jedzie na początek i czeka, aż opuścisz pisak.",
  "Go home at the end" to "Wróć do pozycji domowej na końcu",
)
