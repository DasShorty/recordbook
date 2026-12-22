import {patchState, signalStore, withHooks, withMethods, withState} from '@ngrx/signals';
import {Book, BookId} from '@features/book/models/book.model';
import {inject} from '@angular/core';
import {HttpClient, HttpParams} from '@angular/common/http';
import {httpConfig} from '@environment/environment';
import {Consumer} from '@shared/data/consumer';
import {Page} from '@core/http/model/page.model';

export const BookStore = signalStore(
  {providedIn: 'root'},
  withState({
    activeBook: {} as Book,
    loading: false,
    error: 0 as number | undefined,
    // manager-like state merged here
    books: [] as Book[],
    page: 0,
    size: 10,
    total: 0
  }),
  withMethods(store => {

    const httpClient = inject(HttpClient);

    return {

      getOwnBook(res: Consumer<Book>) {

        patchState(store, {
          error: undefined,
          loading: true
        });

        httpClient.get<Book>(httpConfig.baseUrl + "books/me", {
          withCredentials: true,
          observe: 'response'
        }).subscribe({
          next: (response) => {
            if (!response || response.body == null) {
              patchState(store, {
                error: response?.status,
                loading: false
              });
              return;
            }

            // If book doesn't have weeks, load them separately
            const book = response.body;
            if (!book.weeks || book.weeks.length === 0) {
              this.loadBookWeeks(book.id);
            }

            patchState(store, {
              error: undefined,
              activeBook: book,
              loading: false
            });

            res(book);
          },
          error: (err) => {
            patchState(store, {
              error: err?.status ?? 500,
              loading: false
            });
          }
        })

      },

      loadBookWeeks(bookId: BookId) {
        httpClient.get<Page<any>>(httpConfig.baseUrl + `books/${bookId}/weeks`, {
          withCredentials: true,
          params: {
            page: '0',
            size: '100'
          }
        }).subscribe({
          next: (response) => {
            if (response?.content) {
              const currentBook = store.activeBook();
              patchState(store, {
                activeBook: {
                  ...currentBook,
                  weeks: response.content
                }
              });
            }
          }
        });
      },

      // ---- Manager-like methods migrated into BookStore ----

      loadBookById(bookId: BookId) {
        return httpClient.get<Book>(httpConfig.baseUrl + "books/" + bookId, {
          withCredentials: true
        });
      },

      getBooks(page: number, size: number) {

        const params = new HttpParams()
          .set('page', String(page))
          .set('size', String(size));

        httpClient.get<Page<Book>>(httpConfig.baseUrl + "books", {
          withCredentials: true,
          params: params
        }).subscribe({
          next: (res) => {
            patchState(store, {
              books: res.content,
              page: res.page.number,
              size: res.page.size,
              total: res.page.totalElements
            });
          },
          error: () => {
            // keep previous state; consumer can react via store values
          }
        });

      },

      loadBooks(page: number, size: number, onFinished: Consumer<boolean>) {

        const params = new HttpParams()
          .set('page', String(page))
          .set('size', String(size));

        httpClient.get<Page<Book>>(httpConfig.baseUrl + "books", {
          withCredentials: true,
          params: params,
          observe: 'response'
        }).subscribe({
          next: (response) => {
            if (!response || response.body == null) {
              onFinished(false);
              return;
            }

            const data = response.body;

            patchState(store, {
              books: data.content,
              page: data.page.number,
              size: data.page.size,
              total: data.page.totalElements
            });

            onFinished(true);
          },
          error: () => onFinished(false)
        });

      },

      createBook(traineeId: string, trainerId: string, response: Consumer<Book>) {

        httpClient.post<Book>(httpConfig.baseUrl + "books", {
          trainee: traineeId,
          trainer: trainerId,
        }, {
          withCredentials: true
        }).subscribe({
          next: (res) => {
            response(res);
          },
          error: () => response(null as any)
        });
      },

      updateTrainer(bookId: string, trainerId: string, response: Consumer<{ ok: boolean, data: Book | null }>) {

        httpClient.put<Book>(httpConfig.baseUrl + "books/" + bookId + "/trainer", {
          trainer: trainerId,
        }, {
          withCredentials: true
        }).subscribe({
          next: (res) => {
            // Update local books array
            const books = store.books();
            const updatedBooks = books.map(book =>
              book.id === bookId ? res : book
            );

            patchState(store, {
              books: updatedBooks
            });

            response({ok: true, data: res});
          },
          error: () => {
            response({ok: false, data: null});
          }
        });
      },

      deleteBook(bookId: BookId, response: Consumer<{ ok: boolean, message?: string }>) {
        httpClient.delete<void>(httpConfig.baseUrl + "books/" + bookId, {
          withCredentials: true
        }).subscribe({
          next: () => response({ok: true}),
          error: err => response({ok: false, message: err?.error?.detail})
        });
      },

      downloadPdf(book: Book, response: Consumer<boolean>) {
        this.exportBook(book.id).subscribe({
          next: blob => {
            const url = URL.createObjectURL(blob);
            const link = document.createElement('a');
            link.href = url;
            link.download = `Berichtsheft_${book.trainee?.surname ?? ''}_${book.trainee?.forename ?? ''}.pdf`.replace(/[\\/:*?"<>|\s]+/g, '_');
            link.click();
            URL.revokeObjectURL(url);
            response(true);
          },
          error: () => response(false)
        });
      },

      exportBook(bookId: BookId) {
        return httpClient.get(httpConfig.baseUrl + "books/" + bookId + "/export", {
          withCredentials: true,
          responseType: "blob"
        });
      }

    }

  }),
  withHooks({
    onInit(store) {
      store.getOwnBook(book => {
        patchState(store, {
          activeBook: book,
        })
      });
    }
  })
)
