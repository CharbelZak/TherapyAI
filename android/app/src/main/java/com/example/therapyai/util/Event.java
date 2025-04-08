package com.example.therapyai.util;


/**
 * Used as a wrapper for data that is exposed via a LiveData that represents an event.
 * Helps prevent events (like navigation or SnackBar messages) from firing multiple times
 * on configuration change.
 */
public class Event<T> {

    private T content;
    private boolean hasBeenHandled = false;

    public Event(T content) {
        if (content == null) {
            throw new IllegalArgumentException("Event content cannot be null");
        }
        this.content = content;
    }

    /**
     * Returns the content and prevents its use again.
     */
    public T getContentIfNotHandled() {
        if (hasBeenHandled) {
            return null;
        } else {
            hasBeenHandled = true;
            return content;
        }
    }

    /**
     * Returns the content, even if it's already been handled.
     */
    public T peekContent() {
        return content;
    }

    /**
     * Returns whether the content has already been handled.
     */
    public boolean hasBeenHandled() {
        return hasBeenHandled;
    }
}
