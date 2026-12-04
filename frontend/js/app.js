const DEMO_USER_ID = 1001;
let animals = [];
let favorites = [];
let favoritesOnly = false;

const elements = {
    grid: document.getElementById('animalsGrid'),
    status: document.getElementById('catalogStatus'),
    message: document.getElementById('message'),
    type: document.getElementById('animalType'),
    price: document.getElementById('animalPrice'),
    sort: document.getElementById('animalSort'),
    favoritesCount: document.getElementById('favoritesCount'),
    total: document.getElementById('catalogTotal'),
    count: document.getElementById('catalogCount'),
    allButton: document.getElementById('allAnimalsButton')
};

const animalLabels = { cat: 'Кошка', dog: 'Собака', bird: 'Птица', other: 'Питомец' };
const animalPictures = { cat: '🐱', dog: '🐶', bird: '🐦', other: '🐾' };

function safe(value) {
    return String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    })[char]);
}

function showMessage(text, isError = false) {
    elements.message.className = text ? `status-message${isError ? ' error' : ''}` : '';
    elements.message.textContent = text;
}

async function loadPage() {
    elements.status.textContent = 'Загружаю каталог и избранное…';
    try {
        const [items, saved] = await Promise.all([
            PetAdsAPI.catalog(elements.type.value),
            PetAdsAPI.favorites(DEMO_USER_ID)
        ]);
        animals = Array.isArray(items) ? items : [];
        favorites = Array.isArray(saved) ? saved : [];
        elements.status.textContent = PetAdsAPI.isPagesDemo
            ? 'Демо-страница GitHub Pages · данные хранятся в этом браузере'
            : `Связь с API работает · объявлений: ${animals.length}`;
        elements.total.textContent = animals.length;
        elements.favoritesCount.textContent = favorites.length;
        renderAnimals();
    } catch (error) {
        elements.status.textContent = 'Не удалось подключиться к API';
        elements.count.textContent = 'Каталог временно недоступен';
        const helpText = PetAdsAPI.isPagesDemo ? '' : '. Проверь, что Docker Compose запущен';
        showMessage(`${error.message}${helpText}.`, true);
        elements.grid.innerHTML = '';
    }
}

function renderAnimals() {
    let visible = [...animals];
    if (elements.price.value === 'free') visible = visible.filter(animal => Number(animal.price) === 0);
    if (elements.price.value === 'paid') visible = visible.filter(animal => Number(animal.price) > 0);
    if (favoritesOnly) {
        const savedIds = new Set(favorites.map(item => Number(item.animalId)));
        visible = visible.filter(animal => savedIds.has(Number(animal.id)));
        elements.count.textContent = `${visible.length} в избранном`;
    } else {
        elements.count.textContent = `${visible.length} ${visible.length === 1 ? 'объявление' : 'объявлений'}`;
    }
    switch (elements.sort.value) {
        case 'cheap': visible.sort((a, b) => Number(a.price) - Number(b.price)); break;
        case 'expensive': visible.sort((a, b) => Number(b.price) - Number(a.price)); break;
        case 'young': visible.sort((a, b) => Number(a.age) - Number(b.age)); break;
        default: visible.sort((a, b) => Number(b.id) - Number(a.id));
    }
    elements.allButton.hidden = !favoritesOnly;
    if (!visible.length) {
        elements.grid.innerHTML = '<div class="empty-state"><span>🐾</span><strong>Пока никого не нашли</strong><p>Попробуйте изменить фильтры — возможно, ваш друг просто прячется.</p></div>';
        return;
    }
    const favoriteByAnimal = new Map(favorites.map(item => [Number(item.animalId), item]));
    elements.grid.innerHTML = visible.map(animal => {
        const saved = favoriteByAnimal.get(Number(animal.id));
        const price = Number(animal.price) > 0 ? `${safe(animal.price)} ₽` : 'Отдают бесплатно';
        return `<article class="animal-card">
            <div class="animal-image" aria-hidden="true"><span>${animalPictures[animal.type] || animalPictures.other}</span><i class="image-spark">✳</i></div>
            <div class="animal-header"><h3 class="animal-name">${safe(animal.name)}</h3><span class="animal-badge">${animalLabels[animal.type] || animalLabels.other}</span></div>
            <p class="animal-meta">${safe(animal.breed || 'Порода не указана')} · ${safe(animal.age)} лет</p>
            <p class="animal-desc">${price}</p>
            <div class="animal-actions">
                <button class="favorite-button${saved ? ' active' : ''}" type="button" data-animal-id="${Number(animal.id)}" data-favorite-id="${saved ? Number(saved.id) : ''}">
                    <i class="fa-solid fa-heart"></i> ${saved ? 'Убрать из избранного' : 'В избранное'}
                </button>
            </div>
        </article>`;
    }).join('');
}

elements.grid.addEventListener('click', async event => {
    const button = event.target.closest('[data-animal-id]');
    if (!button) return;
    button.disabled = true;
    try {
        const favoriteId = button.dataset.favoriteId;
        if (favoriteId) await PetAdsAPI.removeFavorite(favoriteId);
        else await PetAdsAPI.addFavorite(DEMO_USER_ID, button.dataset.animalId);
        showMessage(favoriteId ? 'Объявление удалено из избранного.' : 'Объявление добавлено в избранное.');
        await loadPage();
    } catch (error) {
        showMessage(error.message, true);
        button.disabled = false;
    }
});

document.getElementById('filterButton').addEventListener('click', () => {
    favoritesOnly = false;
    loadPage();
});
elements.price.addEventListener('change', renderAnimals);
elements.sort.addEventListener('change', renderAnimals);
document.getElementById('favoritesToggle').addEventListener('click', () => {
    favoritesOnly = !favoritesOnly;
    renderAnimals();
    document.getElementById('animals').scrollIntoView({ behavior: 'smooth' });
});
elements.allButton.addEventListener('click', () => {
    favoritesOnly = false;
    renderAnimals();
});

document.getElementById('createAnimalForm').addEventListener('submit', async event => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const animal = {
        name: String(form.get('name')).trim(),
        type: String(form.get('type')),
        breed: String(form.get('breed')).trim(),
        age: Number(form.get('age')),
        price: Number(form.get('price'))
    };
    try {
        const created = await PetAdsAPI.createAnimal(animal);
        favoritesOnly = false;
        elements.type.value = '';
        elements.price.value = '';
        animals = [created, ...animals.filter(item => Number(item.id) !== Number(created.id))];
        elements.total.textContent = animals.length;
        renderAnimals();
        event.currentTarget.reset();
        const savedText = PetAdsAPI.isPagesDemo
            ? 'В демо-режиме запись хранится локально в браузере.'
            : 'Общий каталог кэшируется до 60 секунд.';
        showMessage(`Объявление «${created.name}» добавлено. ${savedText}`);
        document.getElementById('animals').scrollIntoView({ behavior: 'smooth' });
    } catch (error) {
        showMessage(`Не удалось создать объявление: ${error.message}`, true);
    }
});

loadPage();
