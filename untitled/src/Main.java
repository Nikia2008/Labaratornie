/**
 * Интерфейс, представляющий товар.
 * Содержит методы для получения названия, цены и оценки товара.
 */
interface Product {

    /**
     * Возвращает название товара.
     *
     * @return название товара
     */
    String name();

    /**
     * Возвращает цену товара.
     *
     * @return цена товара
     */
    double price();

    /**
     * Возвращает оценку (рейтинг) товара.
     *
     * @return оценка товара
     */
    double mark();
}

/**
 * Реализация интерфейса {@link Product} — товар первого типа.
 */
class NumOne implements Product {
    /** Название товара. */
    String name;
    /** Цена товара. */
    double price;
    /** Оценка товара. */
    double mark;

    /**
     * Создаёт товар первого типа.
     *
     * @param name  название товара
     * @param price цена товара
     * @param mark  оценка товара
     */
    NumOne(String name, double price, double mark) {
        this.name = name;
        this.price = price;
        this.mark = mark;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return this.name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double price() {
        return this.price;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double mark() {
        return this.mark;
    }
}

/**
 * Реализация интерфейса {@link Product} — товар второго типа.
 */
class NumTwo implements Product {
    /** Название товара. */
    String name;
    /** Цена товара. */
    double price;
    /** Оценка товара. */
    double mark;

    /**
     * Создаёт товар второго типа.
     *
     * @param name  название товара
     * @param price цена товара
     * @param mark  оценка товара
     */
    NumTwo(String name, double price, double mark) {
        this.name = name;
        this.price = price;
        this.mark = mark;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return this.name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double price() {
        return this.price;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double mark() {
        return this.mark;
    }
}

/**
 * Реализация интерфейса {@link Product} — товар третьего типа.
 */
class NumThree implements Product {
    /** Название товара. */
    String name;
    /** Цена товара. */
    double price;
    /** Оценка товара. */
    double mark;

    /**
     * Создаёт товар третьего типа.
     *
     * @param name  название товара
     * @param price цена товара
     * @param mark  оценка товара
     */
    NumThree(String name, double price, double mark) {
        this.name = name;
        this.price = price;
        this.mark = mark;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return this.name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double price() {
        return this.price;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double mark() {
        return this.mark;
    }
}

/**
 * Точка входа в программу.
 * Создаёт товары и пользователей, а затем регистрирует покупки
 * с помощью метода {@link AllClass#last(User, Product)}.
 */
void main() {
    Product numOne = new NumOne("Сыр", 239.99, 3.9);
    Product numTwo = new NumTwo("Колбасу", 135.50, 4.0);
    Product numThree = new NumThree("Молоко", 250.5, 3.35);

    User userOne = new UserOne("Магомед");
    User userTwo = new UserTwo("Паша");
    User userThree = new UserThree("Омар");

    AllClass a1 = new AllClass("0", 0, 0, "0");
    a1.last(userOne, numOne);
    a1.last(userTwo, numTwo);
    a1.last(userThree, numThree);
}

/**
 * Интерфейс, представляющий пользователя системы.
 * Содержит методы аутентификации и получения ника.
 */
interface User {

    /**
     * Выполняет вход пользователя в систему.
     */
    void login();

    /**
     * Выполняет проверку пароля пользователя.
     */
    void pass();

    /**
     * Возвращает ник пользователя.
     *
     * @return ник пользователя
     */
    String nick();
}

/**
 * Реализация интерфейса {@link User} — пользователь первого типа.
 */
class UserOne implements User {
    /** Ник пользователя. */
    String nick;

    /**
     * Создаёт пользователя первого типа.
     *
     * @param nick ник пользователя
     */
    UserOne(String nick) {
        this.nick = nick;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void login() {
        System.out.println(this.nick + " logged");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void pass() {
        System.out.println(this.nick + " passed");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String nick() {
        return this.nick;
    }
}

/**
 * Реализация интерфейса {@link User} — пользователь второго типа.
 */
class UserTwo implements User {
    /** Ник пользователя. */
    String nick;

    /**
     * Создаёт пользователя второго типа.
     *
     * @param name ник пользователя
     */
    UserTwo(String name) {
        this.nick = name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void login() {
        System.out.println(this.nick + " logged");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void pass() {
        System.out.println(this.nick + " passed");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String nick() {
        return this.nick;
    }
}

/**
 * Реализация интерфейса {@link User} — пользователь третьего типа.
 */
class UserThree implements User {
    /** Ник пользователя. */
    String nick;

    /**
     * Создаёт пользователя третьего типа.
     *
     * @param name ник пользователя
     */
    UserThree(String name) {
        this.nick = name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void login() {
        System.out.println(this.nick + " logged");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void pass() {
        System.out.println(this.nick + " passed");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String nick() {
        return this.nick;
    }
}

/**
 * Класс, объединяющий функциональность товара и пользователя.
 * Реализует интерфейсы {@link Product} и {@link User}, а также
 * предоставляет метод для регистрации покупки пользователем товара.
 */
class AllClass implements Product, User {
    /** Название товара. */
    String name;
    /** Цена товара. */
    double price;
    /** Оценка товара. */
    double mark;
    /** Ник пользователя. */
    String nick;

    /**
     * Создаёт объект, совмещающий товар и пользователя.
     *
     * @param name  название товара
     * @param price цена товара
     * @param mark  оценка товара
     * @param nick  ник пользователя
     */
    AllClass(String name, double price, double mark, String nick) {
        this.name = name;
        this.price = price;
        this.mark = mark;
        this.nick = nick;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String name() {
        return this.name;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double price() {
        return this.price;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public double mark() {
        return this.mark;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void login() {
        System.out.println(this.nick + " logged");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void pass() {
        System.out.println(this.nick + " passed");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String nick() {
        return this.nick;
    }

    /**
     * Регистрирует факт покупки товара пользователем
     * и выводит сообщение в консоль.
     *
     * @param user    пользователь, совершивший покупку
     * @param product товар, который был куплен
     */
    public void last(User user, Product product) {
        System.out.println(user.nick() + " купил " + product.name());
    }
}