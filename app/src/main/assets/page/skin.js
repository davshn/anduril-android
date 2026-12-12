// Anduril's styles, adopted by the document before Nod draws anything, so its own colors never flash first.
const sheet = new CSSStyleSheet()
sheet.replaceSync(ANDURIL_CSS)
document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet]
