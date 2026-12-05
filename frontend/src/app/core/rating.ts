/**
 * US14 : note moyenne écrite en toutes lettres (jamais seulement des étoiles ou une couleur).
 * Ex. : 4.5 et 3 → « 4,5/5 · 3 avis » ; 5 et 1 → « 5,0/5 · 1 avis » ; 0 avis → « Aucun avis ».
 */
export function formatRating(avgRating: number, reviewCount: number): string {
  if (!reviewCount) {
    return 'Aucun avis';
  }
  const average = avgRating.toLocaleString('fr-FR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
  return `${average}/5 · ${reviewCount} avis`;
}
