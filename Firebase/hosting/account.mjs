// Deletes everything a player stored, exactly like the apps (App/Firebase/FirebaseRepository.swift
// deleteAccount, Android CloudRepository.deleteAccount). Used by suppression.html and its tests.
// `fs` holds the Firestore functions (from the browser SDK or from npm), so both share this code.

/** Commits writes in order, 400 per batch (Firestore allows 500). */
async function commit(db, fs, writes) {
  for (let i = 0; i < writes.length; i += 400) {
    const batch = fs.writeBatch(db);
    for (const write of writes.slice(i, i + 400)) write(batch);
    await batch.commit();
  }
}

/** Every tournament week (Mondays) from the first one to the one open for sign-ups. */
export function tournamentWeeks(now = Date.now()) {
  const weeks = [];
  for (let ms = Date.parse('2026-11-09T00:00:00Z'); ms <= now + 7 * 86_400_000; ms += 7 * 86_400_000) weeks.push(new Date(ms).toISOString().slice(0, 10));
  return weeks;
}

export async function deleteAccountData(db, uid, fs) {
  const { doc, collection, query, where, getDocs } = fs;
  const owned = async (name, field = 'userId') => (await getDocs(query(collection(db, name), where(field, '==', uid)))).docs;
  const refs = [doc(db, 'users', uid), doc(db, 'users', uid, 'private', 'progress'), doc(db, 'leaderboard', uid),
    doc(db, 'sprintRecords', uid), doc(db, 'sprintRuns', uid),
    // 2.0: the English games' progress, totals and Sprint.
    doc(db, 'users', uid, 'private', 'progress_en'), doc(db, 'en_leaderboard', uid), doc(db, 'en_sprintRecords', uid), doc(db, 'en_sprintRuns', uid)];
  refs.push(...(await getDocs(collection(db, 'users', uid, 'friends'))).docs.map((d) => d.ref));
  refs.push(...(await owned('friendCodes', 'uid')).map((d) => d.ref));
  refs.push(...(await owned('usernames', 'uid')).map((d) => d.ref));
  // Défi du jour (1.7): the Grille and Phrase results.
  for (const name of ['gridResults', 'phraseResults']) refs.push(...(await owned(name, 'uid')).map((d) => d.ref));
  for (const name of ['dailyResults', 'dailySessions', 'en_dailyResults', 'en_dailySessions', 'reports', 'playerReports']) refs.push(...(await owned(name)).map((d) => d.ref));
  // Friend challenges, sent or received: they carry the player's name.
  for (const field of ['from', 'to']) refs.push(...(await owned('challenges', field)).map((d) => d.ref));
  refs.push(...(await owned('challengeInvites', 'from')).map((d) => d.ref));
  // Live duels, and the place in the waiting line for a random opponent.
  for (const field of ['from', 'to']) refs.push(...(await owned('duels', field)).map((d) => d.ref));
  refs.push(doc(db, 'duelQueue', uid));
  // Weekly tournaments since they began: the sign-up and each round's run, deleted without reading.
  for (const week of tournamentWeeks()) {
    refs.push(doc(db, 'tournaments', week, 'players', uid));
    for (let round = 1; round <= 6; round++) refs.push(doc(db, 'tournaments', week, 'runs', `${round}_${uid}`));
  }
  // Approved cards stay in the game without the author's name or id; the other proposals go.
  const authored = await owned('cards', 'createdBy');
  refs.push(...authored.filter((d) => d.data().status !== 'approved').map((d) => d.ref));
  const live = authored.filter((d) => d.data().status === 'approved').map((d) => d.ref);
  // The profile goes first, with the tombstone that lets friends drop this account and the
  // suspension record: the rules only let the daily history and the rest go once it is gone.
  // The tombstone can only be created once, so a deletion cut off halfway resumes without it.
  const tombstone = doc(db, 'deletedUsers', uid);
  const resumed = (await fs.getDoc(tombstone)).exists();
  await commit(db, fs, [
    ...(resumed ? [] : [(b) => b.set(tombstone, { deletedAt: fs.serverTimestamp() })]),
    (b) => b.delete(doc(db, 'banned', uid)),
    ...refs.map((ref) => (b) => b.delete(ref)),
    ...live.map((ref) => (b) => b.update(ref, { createdBy: 'deleted', authorName: fs.deleteField() })),
  ]);
  // Reports naming this player can only be read once the profile is gone.
  const about = await owned('playerReports', 'playerId');
  await commit(db, fs, about.map((d) => (b) => b.delete(d.ref)));
  return { documents: refs.length + about.length + 2, anonymizedCards: live.length, resumed };
}
