// Tests for firestore.rules, run against the local Firestore emulator.
// Run with `npm test` from the firebase/ folder.

import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  collection,
  deleteDoc,
  deleteField,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';

const ISBN = '9780141441146';
const OTHER_ISBN = '9780140328721';
const now = serverTimestamp;

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-tsundoku',
    firestore: {
      rules: readFileSync(fileURLToPath(new URL('../../firestore.rules', import.meta.url)), 'utf8'),
    },
  });
});

after(async () => {
  await env.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
});

const as = (uid) => env.authenticatedContext(uid).firestore();
const anonymous = () => env.unauthenticatedContext().firestore();

/** Writes data with rules switched off, to set the scene for a test. */
async function seed(write) {
  await env.withSecurityRulesDisabled(async (context) => write(context.firestore()));
}

const edition = (extra = {}) => ({ title: 'Jane Eyre', authors: 'Charlotte Brontë', createdAt: now(), updatedAt: now(), ...extra });
const editionRef = (db, isbn = ISBN) => doc(db, 'editions', isbn);
const proposalRef = (db, uid, isbn = ISBN) => doc(db, 'editions', isbn, 'proposals', uid);

/** An existing edition, optionally with facts and other readers' proposals. */
async function seedEdition(fields = {}, proposals = {}) {
  await seed(async (db) => {
    await setDoc(editionRef(db), { title: 'Jane Eyre', authors: 'Charlotte Brontë', createdAt: new Date(), updatedAt: new Date(), ...fields });
    for (const [uid, data] of Object.entries(proposals)) {
      await setDoc(proposalRef(db, uid), { ...data, updatedAt: new Date() });
    }
  });
}

/** Writes the reader's proposal and the edition change together, as the app does. */
function proposeAndUpdate(db, uid, proposal, editionChange) {
  const batch = writeBatch(db);
  batch.set(proposalRef(db, uid), { ...proposal, updatedAt: now() });
  batch.update(editionRef(db), { ...editionChange, updatedAt: now() });
  return batch.commit();
}

describe('editions: reading and creating', () => {
  test('nobody signed out can read the catalogue', async () => {
    await seedEdition();
    await assertFails(getDoc(editionRef(anonymous())));
  });

  test('a signed-in reader can read an edition', async () => {
    await seedEdition();
    await assertSucceeds(getDoc(editionRef(as('ada'))));
  });

  test('a reader can add a newly scanned book', async () => {
    await assertSucceeds(setDoc(editionRef(as('ada')), edition({ publisher: 'Penguin', coverUrl: 'https://covers.openlibrary.org/b/id/1-L.jpg' })));
  });

  test('the document id must be an ISBN-13', async () => {
    await assertFails(setDoc(editionRef(as('ada'), 'not-an-isbn'), edition()));
    await assertFails(setDoc(editionRef(as('ada'), '4006381333931'), edition()));
  });

  test('unknown fields are rejected', async () => {
    await assertFails(setDoc(editionRef(as('ada')), edition({ sponsored: true })));
  });

  test('oversized and wrongly typed values are rejected', async () => {
    await assertFails(setDoc(editionRef(as('ada')), edition({ title: 'x'.repeat(301) })));
    await assertFails(setDoc(editionRef(as('ada')), edition({ title: '' })));
    await assertFails(setDoc(editionRef(as('ada')), edition({ authors: 42 })));
    await assertFails(setDoc(editionRef(as('ada')), edition({ publisher: 'p'.repeat(201) })));
  });

  test('cover images must come from an expected book database', async () => {
    await assertFails(setDoc(editionRef(as('ada')), edition({ coverUrl: 'https://evil.example/cover.jpg' })));
    await assertFails(setDoc(editionRef(as('ada')), edition({ coverUrl: 'http://covers.openlibrary.org/b/id/1-L.jpg' })));
  });

  test('timestamps must be the server time', async () => {
    await assertFails(setDoc(editionRef(as('ada')), edition({ createdAt: new Date('2020-01-01') })));
    await assertFails(setDoc(editionRef(as('ada')), edition({ updatedAt: new Date('2020-01-01') })));
  });

  test('a page count cannot be created without a matching proposal', async () => {
    await assertFails(setDoc(editionRef(as('ada')), edition({ pageCount: 532 })));
  });

  test('a page count can be created together with the reader\'s proposal', async () => {
    const db = as('ada');
    const batch = writeBatch(db);
    batch.set(proposalRef(db, 'ada'), { pageCount: 532, updatedAt: now() });
    batch.set(editionRef(db), edition({ pageCount: 532 }));
    await assertSucceeds(batch.commit());
  });

  test('a created page count must equal the proposal', async () => {
    const db = as('ada');
    const batch = writeBatch(db);
    batch.set(proposalRef(db, 'ada'), { pageCount: 532, updatedAt: now() });
    batch.set(editionRef(db), edition({ pageCount: 999 }));
    await assertFails(batch.commit());
  });

  test('an edition cannot be created already claiming agreement', async () => {
    const db = as('ada');
    const batch = writeBatch(db);
    batch.set(proposalRef(db, 'ada'), { pageCount: 532, updatedAt: now() });
    batch.set(editionRef(db), edition({ pageCount: 532, pageCountAgreedBy: 'bob' }));
    await assertFails(batch.commit());
  });

  test('readers cannot delete editions', async () => {
    await seedEdition();
    await assertFails(deleteDoc(editionRef(as('ada'))));
  });
});

describe('editions: page count', () => {
  test('the first reader to supply a missing page count fills it', async () => {
    await seedEdition();
    await assertSucceeds(proposeAndUpdate(as('ada'), 'ada', { pageCount: 532 }, { pageCount: 532 }));
  });

  test('it cannot be filled with a value that differs from the proposal', async () => {
    await seedEdition();
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 532 }, { pageCount: 600 }));
  });

  test('it cannot be filled without any proposal', async () => {
    await seedEdition();
    await assertFails(updateDoc(editionRef(as('ada')), { pageCount: 532, updatedAt: now() }));
  });

  test('one reader alone cannot change a page count that is already set', async () => {
    await seedEdition({ pageCount: 532 });
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 540 }, { pageCount: 540 }));
  });

  test('a correction goes through when a second reader already proposed the same value', async () => {
    await seedEdition({ pageCount: 532 }, { bob: { pageCount: 540 } });
    await assertSucceeds(proposeAndUpdate(as('ada'), 'ada', { pageCount: 540 }, { pageCount: 540, pageCountAgreedBy: 'bob' }));
  });

  test('a reader cannot name themselves as the second reader', async () => {
    await seedEdition({ pageCount: 532 });
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 540 }, { pageCount: 540, pageCountAgreedBy: 'ada' }));
  });

  test('the named second reader must hold the same value', async () => {
    await seedEdition({ pageCount: 532 }, { bob: { pageCount: 555 } });
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 540 }, { pageCount: 540, pageCountAgreedBy: 'bob' }));
  });

  test('the named second reader must exist', async () => {
    await seedEdition({ pageCount: 532 });
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 540 }, { pageCount: 540, pageCountAgreedBy: 'nobody' }));
  });

  test('a page count cannot be removed', async () => {
    await seedEdition({ pageCount: 532 });
    await assertFails(updateDoc(editionRef(as('ada')), { pageCount: deleteField(), updatedAt: now() }));
  });

  test('out-of-range page counts are rejected', async () => {
    await seedEdition();
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 0 }, { pageCount: 0 }));
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: 20001 }, { pageCount: 20001 }));
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { pageCount: '532' }, { pageCount: '532' }));
  });
});

describe('editions: chapters', () => {
  const chapters = { chapterStarts: '1,15,32', chapterTitles: 'One\nTwo\nThree' };

  test('the first reader to supply chapters fills them', async () => {
    await seedEdition();
    await assertSucceeds(proposeAndUpdate(as('ada'), 'ada', chapters, chapters));
  });

  test('chapter start pages must be digits separated by commas', async () => {
    await seedEdition();
    for (const bad of ['1, 15, 32', 'one,two', '1;15;32', '', '1,15,', '123456']) {
      await assertFails(proposeAndUpdate(as('ada'), 'ada', { chapterStarts: bad }, { chapterStarts: bad }));
    }
  });

  test('a chapter list longer than the limit is rejected', async () => {
    await seedEdition();
    const huge = Array.from({ length: 500 }, (_, i) => 10000 + i).join(',');
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { chapterStarts: huge }, { chapterStarts: huge }));
  });

  test('titles cannot be stored without start pages', async () => {
    await seedEdition();
    await assertFails(proposeAndUpdate(as('ada'), 'ada', { chapterStarts: '1,15' }, { chapterTitles: 'One\nTwo' }));
  });

  test('one reader alone cannot change chapters that are already set', async () => {
    await seedEdition(chapters);
    const mine = { chapterStarts: '1,16,33', chapterTitles: 'One\nTwo\nThree' };
    await assertFails(proposeAndUpdate(as('ada'), 'ada', mine, mine));
  });

  test('a chapter correction goes through with a second reader\'s agreement', async () => {
    await seedEdition(chapters, { bob: { chapterStarts: '1,16,33' } });
    const mine = { chapterStarts: '1,16,33', chapterTitles: 'One\nTwo\nThree' };
    await assertSucceeds(proposeAndUpdate(as('ada'), 'ada', mine, { ...mine, chaptersAgreedBy: 'bob' }));
  });

  test('existing titles cannot be rewritten when the start pages do not change', async () => {
    await seedEdition({ ...chapters, chaptersAgreedBy: 'bob' }, { bob: { chapterStarts: '1,15,32' } });
    const mine = { chapterStarts: '1,15,32', chapterTitles: 'Rude\nWords\nHere' };
    await assertFails(proposeAndUpdate(as('ada'), 'ada', mine, { chapterTitles: mine.chapterTitles }));
  });

  test('missing titles can be filled in for existing start pages', async () => {
    await seedEdition({ chapterStarts: '1,15,32' });
    const mine = { chapterStarts: '1,15,32', chapterTitles: 'One\nTwo\nThree' };
    await assertSucceeds(proposeAndUpdate(as('ada'), 'ada', mine, { chapterTitles: mine.chapterTitles }));
  });

  test('chapters cannot be removed', async () => {
    await seedEdition(chapters);
    await assertFails(updateDoc(editionRef(as('ada')), { chapterStarts: deleteField(), chapterTitles: deleteField(), updatedAt: now() }));
  });
});

describe('editions: identifying details', () => {
  test('the title cannot be changed', async () => {
    await seedEdition();
    await assertFails(updateDoc(editionRef(as('ada')), { title: 'Something Else', updatedAt: now() }));
  });

  test('authors can be filled in when empty but not rewritten', async () => {
    await seedEdition({ authors: '' });
    await assertSucceeds(updateDoc(editionRef(as('ada')), { authors: 'Charlotte Brontë', updatedAt: now() }));
    await assertFails(updateDoc(editionRef(as('bob')), { authors: 'Someone Else', updatedAt: now() }));
  });

  test('a publisher can be added once and not changed or removed', async () => {
    await seedEdition();
    await assertSucceeds(updateDoc(editionRef(as('ada')), { publisher: 'Penguin', updatedAt: now() }));
    await assertFails(updateDoc(editionRef(as('bob')), { publisher: 'Other', updatedAt: now() }));
    await assertFails(updateDoc(editionRef(as('bob')), { publisher: deleteField(), updatedAt: now() }));
  });

  test('an update cannot add unknown fields or skip the server timestamp', async () => {
    await seedEdition();
    await assertFails(updateDoc(editionRef(as('ada')), { hacked: true, updatedAt: now() }));
    await assertFails(updateDoc(editionRef(as('ada')), { publisher: 'Penguin' }));
  });
});

describe('proposals', () => {
  test('a reader can write and delete their own proposal', async () => {
    const db = as('ada');
    await assertSucceeds(setDoc(proposalRef(db, 'ada'), { pageCount: 532, updatedAt: now() }));
    await assertSucceeds(deleteDoc(proposalRef(db, 'ada')));
  });

  test('a reader cannot write or delete someone else\'s proposal', async () => {
    await seedEdition({}, { bob: { pageCount: 532 } });
    await assertFails(setDoc(proposalRef(as('ada'), 'bob'), { pageCount: 540, updatedAt: now() }));
    await assertFails(deleteDoc(proposalRef(as('ada'), 'bob')));
  });

  test('signed-in readers can look for a matching proposal', async () => {
    await seedEdition({}, { bob: { pageCount: 540 } });
    const matching = query(collection(as('ada'), 'editions', ISBN, 'proposals'), where('pageCount', '==', 540));
    await assertSucceeds(getDocs(matching));
    await assertFails(getDocs(collection(anonymous(), 'editions', ISBN, 'proposals')));
  });

  test('invalid proposals are rejected', async () => {
    const db = as('ada');
    await assertFails(setDoc(proposalRef(db, 'ada'), { pageCount: -1, updatedAt: now() }));
    await assertFails(setDoc(proposalRef(db, 'ada'), { pageCount: 532, extra: 1, updatedAt: now() }));
    await assertFails(setDoc(proposalRef(db, 'ada'), { pageCount: 532 }));
    await assertFails(setDoc(proposalRef(db, 'ada'), { chapterTitles: 'x'.repeat(20001), chapterStarts: '1', updatedAt: now() }));
    await assertFails(setDoc(proposalRef(db, 'ada', 'bad-id'), { pageCount: 532, updatedAt: now() }));
  });
});

describe('a reader\'s private data', () => {
  const profile = (extra = {}) => ({ createdAt: now(), updatedAt: now(), ...extra });
  const book = (extra = {}) => ({ title: 'Jane Eyre', authors: 'Charlotte Brontë', status: 'upNext', currentPage: 0, addedAt: now(), updatedAt: now(), ...extra });
  const session = (extra = {}) => ({ bookId: ISBN, startPage: 162, endPage: 184, day: '2026-11-27', loggedAt: now(), ...extra });

  test('a reader can create and read their own profile', async () => {
    const db = as('ada');
    await assertSucceeds(setDoc(doc(db, 'users', 'ada'), profile({ goalDaysPerBook: 14, readingDays: '0,2,4,6' })));
    await assertSucceeds(getDoc(doc(db, 'users', 'ada')));
  });

  test('nobody else can read or write it', async () => {
    await seed((db) => setDoc(doc(db, 'users', 'ada'), { createdAt: new Date(), updatedAt: new Date() }));
    await assertFails(getDoc(doc(as('bob'), 'users', 'ada')));
    await assertFails(setDoc(doc(as('bob'), 'users', 'ada'), profile()));
    await assertFails(getDoc(doc(anonymous(), 'users', 'ada')));
  });

  test('profile values are validated', async () => {
    const db = as('ada');
    await assertFails(setDoc(doc(db, 'users', 'ada'), profile({ goalDaysPerBook: 3 })));
    await assertFails(setDoc(doc(db, 'users', 'ada'), profile({ readingDays: '7,8' })));
    await assertSucceeds(setDoc(doc(db, 'users', 'ada'), profile({ longerDays: '5,6' })));
    await assertFails(setDoc(doc(db, 'users', 'ada'), profile({ longerDays: 'weekends' })));
    await assertFails(setDoc(doc(db, 'users', 'ada'), profile({ isAdmin: true })));
  });

  test('a reader can keep a shelf', async () => {
    const db = as('ada');
    const ref = doc(db, 'users', 'ada', 'books', ISBN);
    await assertSucceeds(setDoc(ref, book({ isbn: ISBN, pageCount: 532, chapterStarts: '1,15,32' })));
    await assertSucceeds(updateDoc(ref, { status: 'reading', currentPage: 22, updatedAt: now() }));
    await assertSucceeds(deleteDoc(ref));
  });

  test('shelf books are validated on create and on update', async () => {
    const db = as('ada');
    const ref = doc(db, 'users', 'ada', 'books', ISBN);
    await assertFails(setDoc(ref, book({ status: 'abandoned' })));
    await assertFails(setDoc(ref, book({ currentPage: -5 })));
    await assertFails(setDoc(ref, book({ note: 'n'.repeat(2001) })));
    await assertFails(setDoc(ref, book({ rating: 9 })));
    await assertSucceeds(setDoc(ref, book()));
    await assertFails(updateDoc(ref, { status: 'abandoned', updatedAt: now() }));
    await assertFails(updateDoc(ref, { addedAt: new Date('2020-01-01'), updatedAt: now() }));
    await assertFails(updateDoc(ref, { title: deleteField(), updatedAt: now() }));
  });

  test('nobody else can see a reader\'s shelf or sessions', async () => {
    await seed(async (db) => {
      await setDoc(doc(db, 'users', 'ada', 'books', ISBN), { title: 'Jane Eyre' });
      await setDoc(doc(db, 'users', 'ada', 'sessions', 's1'), { bookId: ISBN });
    });
    await assertFails(getDoc(doc(as('bob'), 'users', 'ada', 'books', ISBN)));
    await assertFails(getDocs(collection(as('bob'), 'users', 'ada', 'sessions')));
    await assertFails(setDoc(doc(as('bob'), 'users', 'ada', 'books', OTHER_ISBN), book()));
  });

  test('sessions are written once and never edited', async () => {
    const db = as('ada');
    const ref = doc(db, 'users', 'ada', 'sessions', 's1');
    await assertSucceeds(setDoc(ref, session({ minutes: 30, targetPage: 184 })));
    await assertFails(updateDoc(ref, { endPage: 400 }));
    await assertSucceeds(deleteDoc(ref));
  });

  test('sessions are validated', async () => {
    const db = as('ada');
    const ref = doc(db, 'users', 'ada', 'sessions', 's1');
    await assertFails(setDoc(ref, session({ endPage: 100 })));
    await assertFails(setDoc(ref, session({ day: 'yesterday' })));
    await assertFails(setDoc(ref, session({ minutes: 5000 })));
    await assertFails(setDoc(ref, session({ loggedAt: new Date('2020-01-01') })));
    await assertFails(setDoc(ref, session({ mood: 'guilty' })));
  });
});

describe('flags on AI-provided text', () => {
  const flag = (uid, extra = {}) => ({ uid, isbn: ISBN, itemId: 'pick-1', shownText: 'An interview with the author.', createdAt: now(), status: 'open', ...extra });
  const flagRef = (db, uid) => doc(db, 'flags', `${uid}_${ISBN}_pick-1`);
  const seedFlag = () =>
    seed(async (db) => {
      await setDoc(flagRef(db, 'ada'), { uid: 'ada', isbn: ISBN, itemId: 'pick-1', shownText: 'An interview with the author.', createdAt: new Date(), status: 'open' });
      await setDoc(doc(db, 'admins', 'root'), {});
    });

  test('a reader can flag an item, with an optional reason', async () => {
    await assertSucceeds(setDoc(flagRef(as('ada'), 'ada'), flag('ada', { reason: 'Wrong book.' })));
  });

  test('a flag must be in the reader\'s own name and under its fixed id', async () => {
    await assertFails(setDoc(flagRef(as('ada'), 'ada'), flag('bob')));
    await assertFails(setDoc(doc(as('ada'), 'flags', 'anything'), flag('ada')));
    await assertFails(setDoc(flagRef(as('ada'), 'bob'), flag('ada')));
  });

  test('a flag cannot be created already resolved or with oversized text', async () => {
    await assertFails(setDoc(flagRef(as('ada'), 'ada'), flag('ada', { status: 'resolved' })));
    await assertFails(setDoc(flagRef(as('ada'), 'ada'), flag('ada', { resolvedBy: 'ada' })));
    await assertFails(setDoc(flagRef(as('ada'), 'ada'), flag('ada', { shownText: 'x'.repeat(1001) })));
    await assertFails(setDoc(flagRef(as('ada'), 'ada'), flag('ada', { reason: 'x'.repeat(501) })));
  });

  test('only the flagging reader and admins can read a flag', async () => {
    await seedFlag();
    await assertSucceeds(getDoc(flagRef(as('ada'), 'ada')));
    await assertSucceeds(getDoc(flagRef(as('root'), 'ada')));
    await assertFails(getDoc(flagRef(as('bob'), 'ada')));
    await assertFails(getDocs(collection(as('bob'), 'flags')));
  });

  test('readers cannot resolve flags, not even their own', async () => {
    await seedFlag();
    await assertFails(updateDoc(flagRef(as('ada'), 'ada'), { status: 'resolved', resolvedBy: 'ada', resolvedAt: now() }));
  });

  test('an admin can resolve a flag but not rewrite it', async () => {
    await seedFlag();
    await assertFails(updateDoc(flagRef(as('root'), 'ada'), { shownText: 'edited', status: 'resolved', resolvedBy: 'root', resolvedAt: now() }));
    await assertSucceeds(updateDoc(flagRef(as('root'), 'ada'), { status: 'resolved', resolvedBy: 'root', resolvedAt: now() }));
  });
});

describe('admins', () => {
  test('nobody can make themselves an admin', async () => {
    await assertFails(setDoc(doc(as('ada'), 'admins', 'ada'), {}));
    await assertFails(setDoc(doc(as('ada'), 'admins', 'ada'), { role: 'admin' }));
  });

  test('a reader can check only their own admin status', async () => {
    await seed((db) => setDoc(doc(db, 'admins', 'root'), {}));
    await assertSucceeds(getDoc(doc(as('root'), 'admins', 'root')));
    await assertFails(getDoc(doc(as('ada'), 'admins', 'root')));
    await assertFails(getDocs(collection(as('root'), 'admins')));
  });

  test('an admin can correct an edition without a second reader', async () => {
    await seedEdition({ pageCount: 532 });
    await seed((db) => setDoc(doc(db, 'admins', 'root'), {}));
    await assertSucceeds(updateDoc(editionRef(as('root')), { pageCount: 540, title: 'Jane Eyre (corrected)', updatedAt: now() }));
    await assertFails(updateDoc(editionRef(as('root')), { pageCount: -1, updatedAt: now() }));
    await assertSucceeds(deleteDoc(editionRef(as('root'))));
  });
});

describe('everything else', () => {
  test('collections the rules do not mention are closed', async () => {
    await assertFails(setDoc(doc(as('ada'), 'anything', 'x'), { a: 1 }));
    await assertFails(getDoc(doc(as('ada'), 'anything', 'x')));
    await assertFails(setDoc(doc(as('ada'), 'users', 'ada', 'plans', 'p1'), { a: 1 }));
  });
});
