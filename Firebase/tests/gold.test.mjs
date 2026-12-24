// Mot d'or (firestore.rules goldWords / goldSecrets / goldResults) and its weekly schedule (tools/daily.mjs).
import { readFileSync } from 'node:fs';
import { before, after, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, setDoc, getDoc, deleteDoc, serverTimestamp } from 'firebase/firestore';
import { nextSundays, scheduleGold, shiftDay, goldHints } from '../tools/daily.mjs';

let env;
before(async()=>{ env=await initializeTestEnvironment({projectId:'demo-cnsnn-gold',firestore:{rules:readFileSync('firestore.rules','utf8')}}); });
after(async()=>{ await env?.cleanup(); });
beforeEach(async()=>{ await env.clearFirestore(); });

const user=(uid='alice')=>env.authenticatedContext(uid).firestore();
const seed=async(path,data)=>env.withSecurityRulesDisabled(async c=>{await setDoc(doc(c.firestore(),path),data);});
const today=new Date().toISOString().slice(0,10);
// The Sunday closest to now (this week's, or last one's on Monday-Wednesday).
const sunday=(()=>{ const d=new Date(today+'T12:00:00Z').getUTCDay(); return shiftDay(today, d===0?0:(d<=3?-d:7-d)); })();
const week=Array.from({length:7},(_,i)=>shiftDay(sunday,i-6));
const guess=(db,uid,answer,days=week)=>setDoc(doc(db,`goldResults/${uid}_${sunday}`),{userId:uid,sunday,days,answer,at:serverTimestamp()});
const playWeek=async(uid,catchUpDay)=>{ for (const day of week) await seed(`dailyResults/${uid}_${day}`,{userId:uid,day,correct:false,...(day===catchUpDay?{catchUp:true}:{})}); };

test('schedule: one word per Sunday, unplayed words first',()=>{
 assert.deepEqual(nextSundays('2026-12-01',2),['2026-12-06','2026-12-13']);
 assert.deepEqual(nextSundays('2026-12-06',1),['2026-12-13']);
 const words=[{word:'Iode'},{word:'Aria'},{word:'Ohio'}];
 const days=scheduleGold(words,nextSundays('2026-12-01',4),new Map([['IODE','2026-11-29']]));
 assert.equal(days.length,4);
 assert.notEqual(days[0].word,'Iode'); assert.notEqual(days[1].word,'Iode');
});

test('everyone reads the puzzle, nobody the answer, nobody writes them',async()=>{
 await seed(`goldWords/${sunday}`,{consonants:'D',category:'Général',hint:'Mer'});
 await seed(`goldSecrets/${sunday}`,{answer:'IODE'});
 await assertSucceeds(getDoc(doc(user(),`goldWords/${sunday}`)));
 await assertFails(getDoc(doc(user(),`goldSecrets/${sunday}`)));
 await assertFails(setDoc(doc(user(),`goldWords/${sunday}`),{consonants:'X'}));
});

test('a wrong word, a missing day or a catch-up is refused; admins may test any day',async()=>{
 await seed(`goldSecrets/${sunday}`,{answer:'IODE'});
 await seed('admins/boss',{});
 await assertFails(guess(user(),'alice','IODE'));
 await playWeek('bob',week[2]);
 await assertFails(guess(user('bob'),'bob','IODE'));
 // On the Sunday itself, the 7 days are read first (10 documents at most per request): an admin without them is refused.
 const sundayOpen=Date.now()>=Date.parse(sunday+'T00:00:00Z')-14*3600000 && Date.now()<Date.parse(sunday+'T00:00:00Z')+36*3600000;
 if (sundayOpen) await playWeek('boss');
 await assertSucceeds(guess(user('boss'),'boss','IODE'));
 await assertFails(guess(user('boss'),'boss','IDEE'));
 await assertSucceeds(getDoc(doc(user('boss'),`goldResults/boss_${sunday}`)));
 await assertFails(getDoc(doc(user('alice'),`goldResults/boss_${sunday}`)));
});

test('the whole week played on its days opens the word, on Sunday only',async()=>{
 await seed(`goldSecrets/${sunday}`,{answer:'IODE'});
 await playWeek('carl');
 const open=Date.now()>=Date.parse(sunday+'T00:00:00Z')-14*3600000 && Date.now()<Date.parse(sunday+'T00:00:00Z')+36*3600000;
 if (open) { await assertFails(guess(user('carl'),'carl','IDEE')); await assertSucceeds(guess(user('carl'),'carl','IODE')); }
 else await assertFails(guess(user('carl'),'carl','IODE'));
 await assertFails(guess(user('carl'),'carl','IODE',[...week.slice(1),week[6]]));
});

test('the results go with the account only: own ids, once the profile is gone, even unread',async()=>{
 await seed(`goldResults/alice_${sunday}`,{userId:'alice',sunday,days:week,answer:'IODE'});
 await seed('users/carl',{uid:'carl',username:'Carl'});
 await seed(`goldResults/carl_${sunday}`,{userId:'carl',sunday,days:week,answer:'IODE'});
 await assertFails(deleteDoc(doc(user('bob'),`goldResults/alice_${sunday}`)));
 await assertFails(deleteDoc(doc(user('carl'),`goldResults/carl_${sunday}`)));
 await assertSucceeds(deleteDoc(doc(user('alice'),`goldResults/alice_${sunday}`)));
 await assertSucceeds(deleteDoc(doc(user('alice'),`goldResults/alice_2026-12-13`)));
});

test('hints: vowels then placed vowels, never the whole word; readable from the Sunday on, never before',async()=>{
 assert.deepEqual(goldHints('Iode'),{vowels:'EIO',letters:2,steps:['ID','IOD']});
 assert.deepEqual(goldHints('Ksar'),{vowels:'A',letters:0,steps:[]});
 const next=shiftDay(sunday,7);
 // A Sunday already reached: the last one (from Thursday to Saturday, "sunday" is the one to come).
 const past=shiftDay(sunday,-7);
 for (const day of [past,sunday,next]) { await seed(`goldVowels/${day}`,{vowels:'EIO',letters:2}); await seed(`goldLetters/${day}_1`,{shown:'ID'}); }
 await assertSucceeds(getDoc(doc(user(),`goldVowels/${past}`)));
 await assertSucceeds(getDoc(doc(user(),`goldLetters/${past}_1`)));
 const early=Date.now()<Date.parse(next+'T00:00:00Z')-14*3600000;
 if (early) { await assertFails(getDoc(doc(user(),`goldVowels/${next}`))); await assertFails(getDoc(doc(user(),`goldLetters/${next}_1`))); }
 await assertFails(setDoc(doc(user(),`goldVowels/${sunday}`),{vowels:'A'}));
 await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(),`goldVowels/${sunday}`)));
});
