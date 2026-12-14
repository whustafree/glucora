/**
 * Borrado completo y verificado de todos los datos de un usuario en Firestore.
 *
 * Firestore no elimina subcolecciones al borrar un documento, por lo que hay
 * que recorrer el árbol `users/{uid}/**` y borrar documento por documento.
 * Se usa el SDK web cuando está disponible y la REST API de Firestore como
 * fallback (la misma autenticación/base URL que cloudSyncRest.ts). El borrado
 * solo se considera exitoso si TODAS las enumeraciones y eliminaciones
 * terminaron bien: AuthContext conserva la cuenta de Firebase Auth cuando
 * queda cualquier dato en la nube.
 */

import { collection, deleteDoc, doc, getDocs } from 'firebase/firestore';
import { getFirestoreDB, isFirestoreAvailable } from '../firebase/config';
import { getFirestoreRestContext } from './cloudSyncRest';
import { reportError } from './errorReporting';

/**
 * Red de seguridad: si REST no puede enumerar las subcolecciones, al menos se
 * intentan estas conocidas. No sustituye a la enumeración (eso se marca como
 * fallo), pero evita dejar datos obvios sin borrar.
 */
const KNOWN_TOP_LEVEL_COLLECTIONS = [
  'profile',
  'glucose',
  'medications',
  'reminders',
  'foodlog',
  'scheduledNotifications',
  'fcmTokens',
  'notificationLogs',
  'activityLog',
];

export interface ErasureResult {
  /** true solo si no hubo ningún fallo de enumeración o borrado. */
  ok: boolean;
  deleted: number;
  /** Etiquetas de operaciones fallidas (sin rutas ni IDs de usuario). */
  failed: string[];
}

interface Listing<T> {
  values: T[];
  ok: boolean;
}

/** Lista los IDs de subcolección de un documento mediante la REST API. */
async function listCollectionIds(docPath: string): Promise<Listing<string>> {
  try {
    const { token, baseUrl } = await getFirestoreRestContext();
    const ids: string[] = [];
    let pageToken: string | undefined;
    let pages = 0;

    // listCollectionIds es POST en la REST API de Firestore (v1).
    do {
      const res = await fetch(`${baseUrl}/${docPath}:listCollectionIds`, {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${token}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify(pageToken ? { pageToken } : {}),
      });
      if (!res.ok) return { values: [], ok: false };
      const json = (await res.json()) as {
        collectionIds?: string[];
        nextPageToken?: string;
      };
      if (Array.isArray(json.collectionIds)) ids.push(...json.collectionIds);
      pageToken = json.nextPageToken;
      pages += 1;
    } while (pageToken && pages < 50);

    return { values: ids, ok: true };
  } catch {
    return { values: [], ok: false };
  }
}

/**
 * Lista las rutas relativas de los documentos de una colección.
 * Se combinan REST (funciona aunque el SDK esté caído) y SDK (puede encontrar
 * documentos que REST no alcanza a enumerar). `ok` es true si al menos una
 * de las dos enumeraciones funcionó.
 */
async function listDocumentPaths(docPath: string, collectionId: string): Promise<Listing<string>> {
  const paths = new Set<string>();
  let restOk = false;

  try {
    const { token, baseUrl } = await getFirestoreRestContext();
    let pageToken: string | undefined;
    let pages = 0;
    do {
      const url = new URL(`${baseUrl}/${docPath}/${collectionId}`);
      url.searchParams.set('showMissing', 'true');
      if (pageToken) url.searchParams.set('pageToken', pageToken);
      const res = await fetch(url.toString(), {
        method: 'GET',
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!res.ok) throw new Error(`REST list failed: ${res.status}`);
      const json = (await res.json()) as {
        documents?: { name?: string }[];
        nextPageToken?: string;
      };
      const marker = '/documents/';
      for (const entry of json.documents ?? []) {
        const name = entry.name;
        if (!name) continue;
        const index = name.indexOf(marker);
        if (index >= 0) paths.add(name.slice(index + marker.length));
      }
      pageToken = json.nextPageToken;
      restOk = true;
      pages += 1;
    } while (pageToken && pages < 50);
  } catch {
    // El SDK puede completar la enumeración.
  }

  let sdkOk = false;
  try {
    if (isFirestoreAvailable()) {
      const db = getFirestoreDB();
      const snapshot = await getDocs(collection(db, `${docPath}/${collectionId}`));
      snapshot.forEach(documentSnapshot => paths.add(documentSnapshot.ref.path));
      sdkOk = true;
    }
  } catch (err) {
    reportError(err, { operation: 'erase_sdk_list' });
  }

  return { values: [...paths], ok: restOk || sdkOk };
}

/** Borra un documento primero con SDK y, si falla, con la REST API. */
async function deleteDocument(path: string): Promise<boolean> {
  if (isFirestoreAvailable()) {
    try {
      await deleteDoc(doc(getFirestoreDB(), path));
      return true;
    } catch (err) {
      reportError(err, { operation: 'erase_sdk_delete' });
    }
  }

  try {
    const { token, baseUrl } = await getFirestoreRestContext();
    const res = await fetch(`${baseUrl}/${path}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${token}` },
    });
    return res.ok;
  } catch (err) {
    reportError(err, { operation: 'erase_rest_delete' });
    return false;
  }
}

interface ErasureState {
  deleted: number;
  failed: string[];
}

/** Recorre recursivamente todas las subcolecciones por debajo de `docPath`. */
async function eraseUnder(
  docPath: string,
  fallbackCollections: string[],
  state: ErasureState
): Promise<void> {
  const listing = await listCollectionIds(docPath);
  if (!listing.ok) {
    // Sin enumeración no podemos garantizar que no queden datos ocultos.
    state.failed.push(`enumerate(${docPath.split('/').length})`);
  }

  const collectionIds = new Set([...listing.values, ...fallbackCollections]);
  for (const collectionId of collectionIds) {
    const documents = await listDocumentPaths(docPath, collectionId);
    if (!documents.ok) state.failed.push(`list(${collectionId})`);

    for (const childPath of documents.values) {
      // Primero lo anidado: borrar el documento padre no borra sus subcolecciones.
      await eraseUnder(childPath, [], state);
      if (await deleteDocument(childPath)) {
        state.deleted += 1;
      } else {
        state.failed.push(`delete(${collectionId})`);
      }
    }
  }
}

/**
 * Elimina el documento de usuario, todas sus subcolecciones y todo lo anidado.
 * La cuenta de Firebase Auth NO debe borrarse hasta que `ok` sea true.
 */
export async function eraseAllUserData(uid: string): Promise<ErasureResult> {
  const state: ErasureState = { deleted: 0, failed: [] };

  await eraseUnder(`users/${uid}`, KNOWN_TOP_LEVEL_COLLECTIONS, state);

  // Finalmente el documento raíz del usuario.
  if (!(await deleteDocument(`users/${uid}`))) {
    state.failed.push('delete(user)');
  }

  return {
    ok: state.failed.length === 0,
    deleted: state.deleted,
    failed: state.failed,
  };
}
