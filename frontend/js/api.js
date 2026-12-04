const pagesDemo = window.location.hostname === 'ro22-it.github.io';
const demoStorageKey = 'pet-ads-pages-demo-v1';
let cachedDemoState;

const demoAnimals = [
    { id: 1, name: 'Барсик', type: 'cat', breed: 'Британская', age: 1, price: 0 },
    { id: 2, name: 'Рекс', type: 'dog', breed: 'Бульдог', age: 4, price: 10000 },
    { id: 3, name: 'Кеша', type: 'bird', breed: 'Волнистый попугай', age: 1, price: 3000 },
    { id: 4, name: 'Граф', type: 'cat', breed: 'Мейн-кун', age: 2, price: 0 }
];

function demoState() {
    if (cachedDemoState) return cachedDemoState;
    try {
        const saved = JSON.parse(localStorage.getItem(demoStorageKey));
        if (saved && Array.isArray(saved.animals) && Array.isArray(saved.favorites)) {
            cachedDemoState = saved;
        }
    } catch (error) {
        console.warn('Не удалось прочитать демо-данные:', error);
    }
    if (!cachedDemoState) cachedDemoState = { animals: [...demoAnimals], favorites: [] };
    return cachedDemoState;
}

function saveDemoState() {
    try {
        localStorage.setItem(demoStorageKey, JSON.stringify(demoState()));
    } catch (error) {
        console.warn('Не удалось сохранить демо-данные:', error);
    }
}

// В контейнерах запросы идут через Nginx Gateway к настоящим API.
async function requestJson(path, options = {}) {
    const response = await fetch(path, {
        ...options,
        headers: { 'Content-Type': 'application/json', ...options.headers }
    });
    const text = await response.text();
    const data = text ? JSON.parse(text) : null;
    if (!response.ok) throw new Error(data?.error || `Ошибка API: ${response.status}`);
    return data;
}

window.PetAdsAPI = {
    isPagesDemo: pagesDemo,
    async catalog(type = '') {
        if (pagesDemo) {
            const selectedType = type.toLowerCase();
            return demoState().animals.filter(animal => !selectedType || animal.type === selectedType);
        }
        const query = type ? `?type=${encodeURIComponent(type)}` : '';
        return requestJson(`/catalog${query}`);
    },
    async createAnimal(animal) {
        if (pagesDemo) {
            const state = demoState();
            const created = { ...animal, id: Math.max(0, ...state.animals.map(item => Number(item.id))) + 1 };
            state.animals.unshift(created);
            saveDemoState();
            return created;
        }
        return requestJson('/animals', { method: 'POST', body: JSON.stringify(animal) });
    },
    async favorites(userId) {
        if (pagesDemo) return demoState().favorites.filter(item => Number(item.userId) === Number(userId));
        return requestJson(`/favorites?userId=${encodeURIComponent(userId)}`);
    },
    async addFavorite(userId, animalId) {
        if (pagesDemo) {
            const state = demoState();
            const animalNumber = Number(animalId);
            if (!state.favorites.some(item => Number(item.userId) === Number(userId) && Number(item.animalId) === animalNumber)) {
                const nextId = Math.max(0, ...state.favorites.map(item => Number(item.id))) + 1;
                state.favorites.push({ id: nextId, userId: Number(userId), animalId: animalNumber });
                saveDemoState();
            }
            return { userId: Number(userId), animalId: animalNumber };
        }
        return requestJson('/favorites', { method: 'POST', body: JSON.stringify({ userId, animalId }) });
    },
    async removeFavorite(favoriteId) {
        if (pagesDemo) {
            const state = demoState();
            state.favorites = state.favorites.filter(item => Number(item.id) !== Number(favoriteId));
            saveDemoState();
            return { deleted: Number(favoriteId) };
        }
        return requestJson(`/favorites/${encodeURIComponent(favoriteId)}`, { method: 'DELETE' });
    },
    async health() {
        if (pagesDemo) return { status: 'DEMO' };
        return requestJson('/health');
    }
};
