package ifrs.computacao.biblioteca.models;

import jakarta.persistence.*;

/** Meta de livros para um ano. */
@Entity
@Table(name = "reading_goals")
public class ReadingGoal {

    @Id
    @Column(name = "goal_year")
    private Integer year;

    @Column(name = "book_goal", nullable = false)
    private Integer bookGoal;

    public ReadingGoal() {
    }

    public ReadingGoal(Integer year, Integer bookGoal) {
        this.year = year;
        this.bookGoal = bookGoal;
    }

    public Integer getYear() { return year; }
    public Integer getBookGoal() { return bookGoal; }
    public void setBookGoal(Integer bookGoal) { this.bookGoal = bookGoal; }
}
