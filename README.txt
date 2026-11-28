MM Artistry store app - stage 1 (accounts + catalog)

1) Put google-services.json (from Firebase) inside the "app" folder.
2) Create .github/workflows/build.yml in the repository (text given in chat).
3) Firebase > Firestore Database > Rules: paste the contents of firestore.rules, then Publish.
4) Add products in Firestore: collection "products", Auto-ID documents with these fields:
   nameEn (string)    nameAr (string)
   descEn (string)    descAr (string)
   price (number, whole IQD)
   scale (string, e.g. 1:64)   brand (string)   category (string, e.g. diecast car)
   tags (array of strings)     images (array of image URLs)
   video (string, a YouTube link, optional)    inStock (boolean)
Filter buttons in the app are built automatically from the values you enter.
