# Horaires Transports

Application Android pour les horaires des transports en commun d'Île-de-France, dans l'esprit de
*Bonjour RATP*.

- 🔎 **Recherche** de n'importe quel arrêt — métro, RER, Transilien, tram, bus (et Noctilien).
- ⏱️ **Prochains passages** en temps réel, regroupés par ligne et par direction.
- 🧭 **Terminus par passage** affiché quand une même direction mélange plusieurs terminus.
- 🌙 **Premier et dernier passage de la journée** mis en avant par ligne/direction, calculés depuis
  l'horaire théorique — aucune heure codée en dur.
- ⭐ **Favoris** par ligne, affichés sur l'écran d'accueil avec leurs prochains passages.
- 🧩 **Widget d'accueil** listant vos lignes favorites (actualisation uniquement via le bouton ↻).

## Clé API (requise)

L'application utilise l'API **Île-de-France Mobilités PRIM** et nécessite une clé personnelle.

1. Créez un compte gratuit sur **https://prim.iledefrance-mobilites.fr**.
2. Dans votre profil → **« Mes jetons d'authentification »**, créez et copiez votre clé.
3. Abonnez la clé aux jeux de données **Navitia general v2** et **stop-monitoring**.
4. Collez la clé dans le fichier **`local.properties`** à la racine du projet (fichier ignoré par
   git) :

   ```properties
   PRIM_API_KEY=votre_cle_ici
   ```

Sans clé, l'application se lance mais affiche « clé API manquante » à la place des horaires.

## Ouvrir et lancer

Ouvrez le projet dans **Android Studio**, puis lancez l'application sur un appareil ou un émulateur
avec le bouton **Run** ▶.

## Structure du projet

```
data/remote/   Services Retrofit (NavitiaService, SiriService) + DTOs + ApiKeyInterceptor
data/local/    Favoris Room (entité / DAO / base) — favoris au niveau de la ligne
data/          TransitRepository (recherche, tableau des passages, premier/dernier) + FavoritesRepository
domain/        Modèles, correspondance des modes de transport et des couleurs
di/            AppContainer (injection manuelle, détenu par HorairesApp)
ui/            Écrans Compose (Accueil, Recherche, Détail) + ViewModels + thème + navigation
widget/        Glance FavoritesWidget + receiver
```
