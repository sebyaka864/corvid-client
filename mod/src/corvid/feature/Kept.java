package corvid.feature;

/** What Corvid remembers of an entity or tile entity, in the object itself: ScreenTransformer.kept adds the two fields. */
public interface Kept {
    Object corvid$state();

    void corvid$state(Object state);

    Object corvid$box();

    void corvid$box(Object box);
}
